package com.traveltogether.global.websocket;

import java.security.Principal;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.AbstractBrokerMessageHandler;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

/**
 * STOMP 프레임 인증·인가.
 * 브라우저·앱의 WebSocket은 핸드셰이크에 헤더를 넣을 수 없어, 연결 직후 CONNECT 프레임의 Authorization 헤더로 인증한다.
 * 여기서 예외를 던지면 서버가 ERROR 프레임을 보내고 연결을 끊는다.
 * 브로커 스레드에서 처리가 끝난 뒤에도 불리도록(afterMessageHandled) ExecutorChannelInterceptor로 둔다.
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ExecutorChannelInterceptor {

	private static final String BEARER_PREFIX = "Bearer ";
	private static final String APP_PREFIX = "/app/";
	private static final String ERROR_QUEUE = "/user/queue/errors";
	/**
	 * 구독할 수 있는 여행방 주소(지금은 채팅만). 브로커가 와일드카드(/topic/trips/**)도 받아 주므로 정확한 형태만 허용한다.
	 * 다른 도메인의 실시간 주소가 생기면 여기에 경로를 더한다. 예: /topic/trips/{trip_id}/courses
	 * 브로커는 주소를 문자열로 비교하므로, 메시지가 가는 /topic/trips/1/...과 다른 앞자리 0(/01)은 받지 않는다.
	 */
	private static final Pattern TRIP_TOPIC = Pattern.compile("^/topic/trips/([1-9]\\d{0,17})/messages$");

	private final JwtProvider jwtProvider;
	private final MemberService memberService;
	private final TripMemberService tripMemberService;

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (accessor == null || accessor.getCommand() == null) {
			return message;
		}
		StompCommand command = accessor.getCommand();
		if (command == StompCommand.CONNECT) {
			accessor.setUser(authenticate(accessor.getFirstNativeHeader("Authorization")));
		} else if (command == StompCommand.SUBSCRIBE) {
			checkSubscribe(requireMemberId(accessor.getUser()), accessor.getDestination());
		} else if (command == StompCommand.SEND) {
			requireMemberId(accessor.getUser());
			// 클라이언트가 /topic으로 바로 보내면 브로커가 그대로 퍼뜨리므로, 서버 처리(/app)로만 보내게 한다.
			String destination = accessor.getDestination();
			if (destination == null || !destination.startsWith(APP_PREFIX)) {
				throw new CustomException(ErrorCode.FORBIDDEN);
			}
		}
		return message;
	}

	/**
	 * 브로커가 여행방 구독을 등록한 직후 멤버인지 다시 확인하고, 아니면 그 구독을 지운다.
	 * preSend 검사와 등록은 다른 스레드에서 차례로 일어나, 그 사이에 강퇴가 커밋되면 강퇴 쪽 구독 해제
	 * (ChatService.deleteSubscriptions)는 아직 등록되지 않은 구독을 놓친다. 등록 뒤 확인은 그 강퇴 커밋을 반드시 본다.
	 * 알림(40304)은 강퇴 쪽에서 이미 보내므로 여기서는 지우기만 한다.
	 */
	@Override
	public void afterMessageHandled(Message<?> message, MessageChannel channel, MessageHandler handler,
		Exception ex) {
		MessageHeaders headers = message.getHeaders();
		Principal user = SimpMessageHeaderAccessor.getUser(headers);
		if (ex != null || !(handler instanceof AbstractBrokerMessageHandler) || user == null
			|| SimpMessageHeaderAccessor.getMessageType(headers) != SimpMessageType.SUBSCRIBE) {
			return;
		}
		Long tripId = parseTripId(SimpMessageHeaderAccessor.getDestination(headers));
		if (tripId == null) {
			return;
		}
		try {
			tripMemberService.getActiveTripMember(tripId, Long.valueOf(user.getName()));
		} catch (CustomException e) {
			handler.handleMessage(unsubscribeMessage(headers));
		}
	}

	/** JwtAuthenticationFilter와 같은 기준: 토큰이 유효하고 DB 회원의 이메일과 같아야 한다 */
	private UsernamePasswordAuthenticationToken authenticate(String header) {
		if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
		CustomMemberDetails details = jwtProvider.parseAccessToken(header.substring(BEARER_PREFIX.length()));
		Member member = memberService.getMember(details.memberId());
		if (!Objects.equals(member.getEmail(), details.email())) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
		return UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities());
	}

	/** 여행방은 현재 멤버만, 개인 에러 채널은 누구나 구독할 수 있다. 그 밖의 주소는 막는다 */
	private void checkSubscribe(Long memberId, String destination) {
		if (ERROR_QUEUE.equals(destination)) {
			return;
		}
		Long tripId = parseTripId(destination);
		if (tripId == null) {
			throw new CustomException(ErrorCode.FORBIDDEN);
		}
		tripMemberService.getActiveTripMember(tripId, memberId);
	}

	/** 여행방 주소면 여행 id, 아니면 null */
	private Long parseTripId(String destination) {
		Matcher matcher = destination == null ? null : TRIP_TOPIC.matcher(destination);
		return matcher != null && matcher.matches() ? Long.valueOf(matcher.group(1)) : null;
	}

	/** 클라이언트가 보내는 UNSUBSCRIBE와 같은 메시지. 같은 연결·구독 id로 브로커에서 그 구독을 지운다 */
	private Message<byte[]> unsubscribeMessage(MessageHeaders subscribeHeaders) {
		SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.UNSUBSCRIBE);
		accessor.setSessionId(SimpMessageHeaderAccessor.getSessionId(subscribeHeaders));
		accessor.setSubscriptionId(SimpMessageHeaderAccessor.getSubscriptionId(subscribeHeaders));
		accessor.setUser(SimpMessageHeaderAccessor.getUser(subscribeHeaders));
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}

	/** CONNECT에서 인증한 회원 id. 회원 id를 사용자 이름으로 쓴다(CustomMemberDetails.getUsername) */
	private Long requireMemberId(Principal user) {
		if (user == null) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
		return Long.valueOf(user.getName());
	}
}
