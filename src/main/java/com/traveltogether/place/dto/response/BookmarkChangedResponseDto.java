package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 북마크방으로 보내는 알림. 바뀐 내용은 담지 않으며, 앱은 받으면 목록을 다시 조회한다 */
public record BookmarkChangedResponseDto(@JsonProperty("trip_id") Long tripId) {

	public static BookmarkChangedResponseDto of(Long tripId) {
		return new BookmarkChangedResponseDto(tripId);
	}
}
