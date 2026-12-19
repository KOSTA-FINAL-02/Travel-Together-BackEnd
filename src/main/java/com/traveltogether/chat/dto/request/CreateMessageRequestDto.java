package com.traveltogether.chat.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 채팅 메시지 보내기 요청 (STOMP /app/trips/{trip_id}/messages) */
public record CreateMessageRequestDto(
	@JsonProperty("content") @NotBlank(message = "메시지를 입력해 주세요.")
	@Size(max = 1000, message = "메시지는 1000자까지 보낼 수 있습니다.") String content
) {
}
