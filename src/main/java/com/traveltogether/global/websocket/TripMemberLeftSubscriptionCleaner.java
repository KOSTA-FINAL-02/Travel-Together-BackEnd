package com.traveltogether.global.websocket;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.websocket.dto.response.DeleteTripMemberResponseDto;
import com.traveltogether.trip.event.TripMemberLeftEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 여행에서 나가거나 강퇴되면(TripMemberLeftEvent) 그 회원의 여행방 구독(채팅·코스)을 서버가 지우고 본인에게 알린다.
 * 권한이 철회된 회원이 연결을 유지한 채 이후의 채팅·코스 변경을 계속 받지 않게 한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TripMemberLeftSubscriptionCleaner {

	/** 공통 알림 큐. convertAndSendToUser가 앞에 /user를 붙이므로 여기서는 뺀다 */
	private static final String NOTICE_QUEUE = "/queue/errors";

	private final TripSubscriptionManager tripSubscriptionManager;
	private final SimpMessagingTemplate messagingTemplate;

	/**
	 * 탈퇴·강퇴가 커밋된 뒤에 구독을 지우고 REMOVED_FROM_TRIP(data: trip_id)을 그 회원의 모든 연결에 보낸다.
	 * 롤백되면 불리지 않아 구독이 남는다. 다른 회원의 구독은 건드리지 않는다.
	 * 이 정리와 구독 등록이 겹치면, 등록 직후 재확인(StompAuthChannelInterceptor.afterMessageHandled)이 커밋된 탈퇴를 보고 지운다.
	 * 이미 커밋된 뒤라 정리에 실패해도 탈퇴·강퇴 요청은 성공으로 끝나야 하므로 예외는 로그만 남긴다.
	 */
	@TransactionalEventListener(fallbackExecution = true)
	public void deleteSubscriptions(TripMemberLeftEvent event) {
		try {
			tripSubscriptionManager.deleteSubscriptions(event.tripId(), event.memberId());
			ErrorCode errorCode = ErrorCode.REMOVED_FROM_TRIP;
			messagingTemplate.convertAndSendToUser(String.valueOf(event.memberId()), NOTICE_QUEUE,
				new BaseResponseDto<>(errorCode.getCode(), errorCode.getMessage(),
					DeleteTripMemberResponseDto.of(event.tripId())));
		} catch (RuntimeException e) {
			log.warn("[WS] LEFT TRIP CLEANUP FAILED trip={} member={}", event.tripId(), event.memberId(), e);
		}
	}
}
