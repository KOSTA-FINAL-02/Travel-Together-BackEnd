package com.traveltogether.chat.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 여행방 구독이 해제된 회원에게 보내는 알림의 data. 연결 하나로 여러 방을 들을 수 있어 어느 방인지 알려 준다 */
public record DeleteSubscriptionsResponseDto(
	@JsonProperty("trip_id") Long tripId
) {

	public static DeleteSubscriptionsResponseDto of(Long tripId) {
		return new DeleteSubscriptionsResponseDto(tripId);
	}
}
