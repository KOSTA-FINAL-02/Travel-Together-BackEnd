package com.traveltogether.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.security.Principal;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.service.TripMemberService;

/** STOMP 인증 인터셉터 테스트. 회원·여행 멤버 확인은 mock으로 대체한다 */
class StompAuthChannelInterceptorTest {

	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor(
		mock(JwtProvider.class), mock(MemberService.class), tripMemberService);
	private final MessageChannel channel = mock(MessageChannel.class);

	/** 여행방 주소를 구독하면 그 여행의 현재 멤버인지 확인한다 */
	@Test
	void subscribeTest() {
		Message<byte[]> message = subscribe("/topic/trips/1/messages");

		assertThat(interceptor.preSend(message, channel)).isSameAs(message);
		verify(tripMemberService).getActiveTripMember(1L, 2L);
	}

	/** 앞자리 0 주소는 메시지가 가는 주소와 문자열이 달라 받을 수 없으므로 구독을 거절한다 */
	@Test
	void subscribeLeadingZeroTest() {
		assertThatThrownBy(() -> interceptor.preSend(subscribe("/topic/trips/01/messages"), channel))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(tripMemberService, never()).getActiveTripMember(anyLong(), anyLong());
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
