package com.traveltogether.global.websocket.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 여행에서 나갔거나 강퇴됨 알림(/user/queue/errors, REMOVED_FROM_TRIP)의 data. 앱은 trip_id로 그 여행 화면을 빠져나간다 */
public record DeleteTripMemberResponseDto(
	@JsonProperty("trip_id") Long tripId
) {

	public static DeleteTripMemberResponseDto of(Long tripId) {
		return new DeleteTripMemberResponseDto(tripId);
	}
}
