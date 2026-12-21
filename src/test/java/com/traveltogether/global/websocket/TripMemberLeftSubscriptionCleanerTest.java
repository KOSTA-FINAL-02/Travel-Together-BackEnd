package com.traveltogether.global.websocket;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.websocket.dto.response.DeleteTripMemberResponseDto;
import com.traveltogether.trip.event.TripMemberLeftEvent;

/** 탈퇴·강퇴 구독 정리 테스트. 구독 정리와 메시지 템플릿은 mock으로 대체한다 */
class TripMemberLeftSubscriptionCleanerTest {

	private final TripSubscriptionManager tripSubscriptionManager = mock(TripSubscriptionManager.class);
	private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
	private final TripMemberLeftSubscriptionCleaner cleaner =
		new TripMemberLeftSubscriptionCleaner(tripSubscriptionManager, messagingTemplate);

	/** 그 회원의 여행방 구독을 지운 뒤, 그 회원에게 REMOVED_FROM_TRIP(data: trip_id)을 보낸다 */
	@Test
	void deleteSubscriptionsTest() {
		cleaner.deleteSubscriptions(new TripMemberLeftEvent(5L, 2L));

		InOrder order = inOrder(tripSubscriptionManager, messagingTemplate);
		order.verify(tripSubscriptionManager).deleteSubscriptions(5L, 2L);
		ErrorCode errorCode = ErrorCode.REMOVED_FROM_TRIP;
		order.verify(messagingTemplate).convertAndSendToUser("2", "/queue/errors",
			new BaseResponseDto<>(errorCode.getCode(), errorCode.getMessage(), DeleteTripMemberResponseDto.of(5L)));
	}

	/** 탈퇴·강퇴는 이미 커밋된 뒤라, 정리에 실패해도 예외를 밖으로 던지지 않는다 */
	@Test
	void deleteSubscriptionsFailureTest() {
		doThrow(new IllegalStateException("broker unavailable"))
			.when(messagingTemplate).convertAndSendToUser(anyString(), anyString(), any(Object.class));

		assertThatCode(() -> cleaner.deleteSubscriptions(new TripMemberLeftEvent(5L, 2L)))
			.doesNotThrowAnyException();
	}
}
