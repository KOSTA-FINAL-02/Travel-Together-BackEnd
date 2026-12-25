package com.traveltogether.notification.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.notification.enums.NotificationType;

import jakarta.validation.constraints.NotNull;

/** 한 여행의 같은 종류 알림을 모두 읽음 처리하는 요청 */
public record ReadNotificationsRequestDto(
	@JsonProperty("trip_id") @NotNull Long tripId,
	@JsonProperty("notification_type") @NotNull NotificationType notificationType
) {
}
