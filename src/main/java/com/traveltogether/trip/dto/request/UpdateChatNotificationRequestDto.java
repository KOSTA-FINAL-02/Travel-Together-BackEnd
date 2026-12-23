package com.traveltogether.trip.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

/** 이 여행방의 채팅 알림 켜기(true)·끄기(false) 요청 */
public record UpdateChatNotificationRequestDto(
    @JsonProperty("enabled") @NotNull Boolean enabled
) {
}
