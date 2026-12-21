package com.traveltogether.global.websocket.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 구독 거절 알림(/user/queue/errors)의 data. 앱은 destination으로 그 구독을 정리하고 다시 구독하지 않는다.
 * trip_id는 여행방 주소가 아니면 null이다
 */
public record RejectSubscriptionResponseDto(
	@JsonProperty("trip_id") Long tripId,
	@JsonProperty("destination") String destination
) {

	public static RejectSubscriptionResponseDto of(Long tripId, String destination) {
		return new RejectSubscriptionResponseDto(tripId, destination);
	}
}
