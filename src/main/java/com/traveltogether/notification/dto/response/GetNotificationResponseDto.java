package com.traveltogether.notification.dto.response;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.notification.entity.Notification;
import com.traveltogether.notification.enums.NotificationType;

/** 알림 목록의 알림 하나. read_at이 null이면 안 읽은 알림이다 */
public record GetNotificationResponseDto(
	@JsonProperty("notification_id") Long notificationId,
	@JsonProperty("trip_id") Long tripId,
	@JsonProperty("trip_name") String tripName,
	@JsonProperty("notification_type") NotificationType notificationType,
	@JsonProperty("target_id") Long targetId,
	@JsonProperty("content") String content,
	@JsonProperty("read_at") LocalDateTime readAt,
	@JsonProperty("created_at") LocalDateTime createdAt
) {

	public static GetNotificationResponseDto from(Notification notification) {
		return new GetNotificationResponseDto(notification.getId(), notification.getTrip().getId(),
			notification.getTrip().getTripName(), notification.getNotificationType(), notification.getTargetId(),
			notification.getContent(), notification.getReadAt(), notification.getCreatedAt());
	}
}
