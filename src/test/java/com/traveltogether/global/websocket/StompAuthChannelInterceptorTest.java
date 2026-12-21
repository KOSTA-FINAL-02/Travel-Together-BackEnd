package com.traveltogether.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.Principal;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.global.websocket.dto.response.RejectSubscriptionResponseDto;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.service.TripMemberService;

/** STOMP 인증 인터셉터 테스트. 회원·여행 멤버 확인은 mock으로 대체한다 */
class StompAuthChannelInterceptorTest {

	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
	@SuppressWarnings("unchecked")
	private final ObjectProvider<SimpMessagingTemplate> messagingTemplateProvider = mock(ObjectProvider.class);
	private final StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor(
		mock(JwtProvider.class), mock(MemberService.class), tripMemberService, messagingTemplateProvider);
	private final MessageChannel channel = mock(MessageChannel.class);

	@BeforeEach
	void setUp() {
		when(messagingTemplateProvider.getObject()).thenReturn(messagingTemplate);
	}

	/** 여행방 주소를 구독하면 그 여행의 현재 멤버인지 확인한다 */
	@Test
	void subscribeTest() {
		Message<byte[]> message = subscribe("/topic/trips/1/messages");

		assertThat(interceptor.preSend(message, channel)).isSameAs(message);
		verify(tripMemberService).getActiveTripMember(1L, 2L);
	}

	/** 코스방 주소도 채팅방처럼 그 여행의 현재 멤버면 구독할 수 있다 */
	@Test
	void subscribeCoursesTest() {
		Message<byte[]> message = subscribe("/topic/trips/1/courses");

		assertThat(interceptor.preSend(message, channel)).isSameAs(message);
		verify(tripMemberService).getActiveTripMember(1L, 2L);
	}

	/** 개인 큐(공통 알림, 채팅 에러)는 여행 멤버 확인 없이 구독할 수 있다 */
	@Test
	void subscribeUserQueueTest() {
		Message<byte[]> notices = subscribe("/user/queue/errors");
		Message<byte[]> chatErrors = subscribe("/user/queue/chat-errors");

		assertThat(interceptor.preSend(notices, channel)).isSameAs(notices);
		assertThat(interceptor.preSend(chatErrors, channel)).isSameAs(chatErrors);
		verify(tripMemberService, never()).getActiveTripMember(anyLong(), anyLong());
	}

	/** 허용 목록에 없는 개인 큐는 구독을 거절한다. 예외 대신 그 구독만 버리고(null) 그 연결에 알린다 */
	@Test
	void subscribeUnknownUserQueueTest() {
		assertThat(interceptor.preSend(subscribe("/user/queue/course-errors"), channel)).isNull();
		verifyRejected(ErrorCode.FORBIDDEN, null, "/user/queue/course-errors");
	}

	/** 앞자리 0 주소는 메시지가 가는 주소와 문자열이 달라 받을 수 없으므로 구독을 거절한다 */
	@Test
	void subscribeLeadingZeroTest() {
		assertThat(interceptor.preSend(subscribe("/topic/trips/01/messages"), channel)).isNull();
		verify(tripMemberService, never()).getActiveTripMember(anyLong(), anyLong());
		verifyRejected(ErrorCode.FORBIDDEN, null, "/topic/trips/01/messages");
	}

	/** 여행 멤버가 아니면 그 여행방 구독을 버리고, 거절 이유와 여행 id를 그 연결에 알린다 */
	@Test
	void subscribeNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThat(interceptor.preSend(subscribe("/topic/trips/1/messages"), channel)).isNull();
		verifyRejected(ErrorCode.FORBIDDEN, 1L, "/topic/trips/1/messages");
	}

	/** 등록 직후 확인에서 멤버가 아니면(그 사이 강퇴) 같은 연결·구독 id의 UNSUBSCRIBE를 브로커에 넣는다 */
	@Test
	void afterSubscribeRemovedTest() {
		SimpleBrokerMessageHandler broker = mock(SimpleBrokerMessageHandler.class);
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		interceptor.afterMessageHandled(subscribe("/topic/trips/1/messages"), channel, broker, null);

		ArgumentCaptor<Message<?>> captor = ArgumentCaptor.forClass(Message.class);
		verify(broker).handleMessage(captor.capture());
		SimpMessageHeaderAccessor sent = SimpMessageHeaderAccessor.wrap(captor.getValue());
		assertThat(sent.getMessageType()).isEqualTo(SimpMessageType.UNSUBSCRIBE);
		assertThat(sent.getSessionId()).isEqualTo("sess-1");
		assertThat(sent.getSubscriptionId()).isEqualTo("sub-1");
	}

	/** 등록 직후에도 멤버면 구독을 그대로 둔다 */
	@Test
	void afterSubscribeMemberTest() {
		SimpleBrokerMessageHandler broker = mock(SimpleBrokerMessageHandler.class);

		interceptor.afterMessageHandled(subscribe("/topic/trips/1/messages"), channel, broker, null);

		verify(tripMemberService).getActiveTripMember(1L, 2L);
		verify(broker, never()).handleMessage(any());
	}

	/** 브로커가 아닌 핸들러(@MessageMapping 처리 등), 처리 중 예외, 개인 에러 채널은 다시 확인하지 않는다 */
	@Test
	void afterSubscribeSkipTest() {
		MessageHandler other = mock(MessageHandler.class);
		SimpleBrokerMessageHandler broker = mock(SimpleBrokerMessageHandler.class);

		interceptor.afterMessageHandled(subscribe("/topic/trips/1/messages"), channel, other, null);
		interceptor.afterMessageHandled(subscribe("/topic/trips/1/messages"), channel, broker,
			new IllegalStateException());
		interceptor.afterMessageHandled(subscribe("/user/queue/errors"), channel, broker, null);

		verifyNoInteractions(tripMemberService, other, broker);
	}

	/** 회원 2의 연결 sess-1에만 /user/queue/errors로 거절 알림({ code, message, data: { trip_id, destination } })을 보냈는지 */
	@SuppressWarnings("unchecked")
	private void verifyRejected(ErrorCode errorCode, Long tripId, String destination) {
		ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
		ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass(Map.class);
		verify(messagingTemplate).convertAndSendToUser(eq("2"), eq("/queue/errors"), payload.capture(),
			headers.capture());
		assertThat(payload.getValue()).isEqualTo(new BaseResponseDto<>(errorCode.getCode(), errorCode.getMessage(),
			RejectSubscriptionResponseDto.of(tripId, destination)));
		assertThat(SimpMessageHeaderAccessor.getSessionId(headers.getValue())).isEqualTo("sess-1");
	}

	/** 회원 2가 연결 sess-1에서 구독 sub-1로 보낸 SUBSCRIBE 프레임 */
	private Message<byte[]> subscribe(String destination) {
		StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
		Principal user = () -> "2";
		accessor.setUser(user);
		accessor.setSessionId("sess-1");
		accessor.setSubscriptionId("sub-1");
		accessor.setDestination(destination);
		accessor.setLeaveMutable(true);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}
}
