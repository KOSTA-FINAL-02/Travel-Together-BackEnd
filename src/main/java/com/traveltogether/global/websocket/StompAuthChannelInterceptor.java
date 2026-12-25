package com.traveltogether.global.websocket;

import java.security.Principal;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.ObjectProvider;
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
import lombok.extern.slf4j.Slf4j;

/**
 * STOMP 프레임 인증·인가.
 * 브라우저·앱의 WebSocket은 핸드셰이크에 헤더를 넣을 수 없어, 연결 직후 CONNECT 프레임의 Authorization 헤더로 인증한다.
 * CONNECT·SEND 검사에서 예외를 던지면 서버가 ERROR 프레임을 보내고 연결을 끊는다.
 * SUBSCRIBE 거절은 연결을 끊지 않는다. 연결 하나를 여러 기능(채팅·코스)이 함께 쓰므로, 그 구독 신청만 버리고
 * 그 연결의 /user/queue/errors 구독으로 거절 이유를 바로 알린다(SubscriptionRejectNotifier). 그 연결이 이 큐를
 * 구독하지 않았으면 알릴 곳이 없으므로 예전처럼 ERROR 프레임으로 알리고 연결을 끊는다.
 * 앱은 연결 직후 이 큐를 먼저 구독해야 연결 종료 없이 거절을 받는다. 이 큐는 연결마다 하나만 구독할 수 있다(두 번째는 거절).
 * 브로커 스레드에서 처리가 끝난 뒤에도 불리도록(afterMessageHandled) ExecutorChannelInterceptor로 둔다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ExecutorChannelInterceptor {

	private static final String BEARER_PREFIX = "Bearer ";
	private static final String APP_PREFIX = "/app/";
	/**
	 * 나에게만 오는 개인 큐. /user/queue/errors는 강퇴 같은 공통 알림, 나머지는 기능별 보내기 실패다.
	 * 다른 도메인이 소켓으로 보내기를 받으면 그 도메인의 에러 큐를 여기에 더한다. 예: /user/queue/course-errors
	 */
	private static final Set<String> USER_QUEUES = Set.of(SubscriptionRejectNotifier.NOTICE_QUEUE,
		"/user/queue/chat-errors");
	/**
	 * 구독할 수 있는 여행방 주소(채팅 /messages, 코스 /courses, 북마크 /bookmarks). 브로커가 와일드카드(/topic/trips/**)도 받아 주므로
	 * 정확한 형태만 허용한다. 다른 도메인의 실시간 주소가 생기면 여기와 TripSubscriptionManager의 주소 목록에 더한다.
	 * 브로커는 주소를 문자열로 비교하므로, 메시지가 가는 /topic/trips/1/...과 다른 앞자리 0(/01)은 받지 않는다.
	 */
	private static final Pattern TRIP_TOPIC = Pattern.compile("^/topic/trips/([1-9]\\d{0,17})/(messages|courses|bookmarks)$");

	private final JwtProvider jwtProvider;
	private final MemberService memberService;
	private final TripMemberService tripMemberService;
	/**
	 * 구독 거절 알림. 필요할 때 꺼낸다. 이 인터셉터는 웹소켓 설정이 만들어질 때 필요하고, 알림은 그 설정이 만드는
	 * 연결 출력 채널을 쓰므로 생성자에서 바로 받으면 순환 참조가 생길 수 있다
	 */
	private final ObjectProvider<SubscriptionRejectNotifier> rejectNotifierProvider;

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
			String destination = accessor.getDestination();
			ErrorCode rejected = checkSubscribe(requireMemberId(accessor.getUser()), destination);
			if (rejected == null && SubscriptionRejectNotifier.NOTICE_QUEUE.equals(destination)
				&& !rejectNotifierProvider.getObject()
				.addNoticeSubscription(accessor.getSessionId(), accessor.getSubscriptionId())) {
				// 알림 큐는 연결마다 하나다. 받은 순서대로 들어오는 여기서 기록하고, 이미 있으면 이 두 번째 신청만 거절한다.
				// 기존 알림 큐 구독과 그 기록은 그대로 두고, 거절은 그 구독으로 알린다
				rejected = ErrorCode.FORBIDDEN;
			}
			if (rejected != null) {
				// 예외를 던지면 연결 전체가 닫혀 다른 구독(다른 여행 채팅 등)까지 끊긴다. 이 구독 신청만 버리고 그 연결에 알린다
				if (rejectNotifierProvider.getObject()
					.notifyRejected(accessor.getSessionId(), rejected, parseTripId(destination), destination)) {
					log.warn("[WS] REJECT SUBSCRIBE session={} dest={} code={}", accessor.getSessionId(), destination,
						rejected.getCode());
					return null;
				}
				// 알림 큐를 구독하지 않은 연결은 알릴 곳이 없어, 앱이 없는 구독을 계속 가진 것으로 알게 된다.
				// 그때는 예전처럼 ERROR 프레임(연결 종료)으로 알린다. 거절 로그는 StompErrorHandler가 남긴다
				throw new CustomException(rejected);
			}
		} else if (command == StompCommand.UNSUBSCRIBE) {
			rejectNotifierProvider.getObject()
				.removeSubscription(accessor.getSessionId(), accessor.getSubscriptionId());
		} else if (command == StompCommand.DISCONNECT) {
			// 앱이 보낸 DISCONNECT와, 연결이 끊길 때 서버가 넣는 DISCONNECT 모두 여기로 온다
			rejectNotifierProvider.getObject().removeSession(accessor.getSessionId());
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
	 * (TripMemberLeftSubscriptionCleaner)는 아직 등록되지 않은 구독을 놓친다. 등록 뒤 확인은 그 강퇴 커밋을 반드시 본다.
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
			log.info("[WS] FORCED UNSUBSCRIBE session={} member={} dest={} code={}",
				SimpMessageHeaderAccessor.getSessionId(headers), user.getName(),
				SimpMessageHeaderAccessor.getDestination(headers), e.getErrorCode().getCode());
			handler.handleMessage(TripSubscriptionManager.unsubscribeMessage(
				SimpMessageHeaderAccessor.getSessionId(headers),
				SimpMessageHeaderAccessor.getSubscriptionId(headers), user));
		}
	}

	/** JwtAuthenticationFilter와 같은 기준: 토큰이 유효하고 DB 회원의 이메일과 같아야 한다 */
	private UsernamePasswordAuthenticationToken authenticate(String header) {
		if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
		CustomMemberDetails details = jwtProvider.parseAccessToken(header.substring(BEARER_PREFIX.length()));
		Member member = memberService.getMember(details.memberId());
		if (member.isWithdrawn() || !Objects.equals(member.getEmail(), details.email())) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
		return UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities());
	}

	/**
	 * 여행방은 현재 멤버만, 개인 큐는 누구나 구독할 수 있다. 그 밖의 주소는 막는다. 통과면 null, 거절이면 그 이유.
	 * 주소가 없는 구독도 막는다. Set.of로 만든 USER_QUEUES는 null을 넣으면 NullPointerException을 던지므로 먼저 거른다
	 */
	private ErrorCode checkSubscribe(Long memberId, String destination) {
		if (destination == null) {
			return ErrorCode.FORBIDDEN;
		}
		if (USER_QUEUES.contains(destination)) {
			return null;
		}
		Long tripId = parseTripId(destination);
		if (tripId == null) {
			return ErrorCode.FORBIDDEN;
		}
		try {
			tripMemberService.getActiveTripMember(tripId, memberId);
			return null;
		} catch (CustomException e) {
			return e.getErrorCode();
		}
	}

	/** 여행방 주소면 여행 id, 아니면 null */
	private Long parseTripId(String destination) {
		Matcher matcher = destination == null ? null : TRIP_TOPIC.matcher(destination);
		return matcher != null && matcher.matches() ? Long.valueOf(matcher.group(1)) : null;
	}

	/** CONNECT에서 인증한 회원 id. 회원 id를 사용자 이름으로 쓴다(CustomMemberDetails.getUsername) */
	private Long requireMemberId(Principal user) {
		if (user == null) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
		return Long.valueOf(user.getName());
	}
}
