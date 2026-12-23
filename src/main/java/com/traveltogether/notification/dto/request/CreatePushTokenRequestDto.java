package com.traveltogether.notification.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 푸시 토큰 등록 요청. 앱의 getExpoPushTokenAsync가 준 값을 그대로 보낸다 */
public record CreatePushTokenRequestDto(
	@JsonProperty("token") @NotBlank @Size(max = 255)
	@Pattern(regexp = "Expo(nent)?PushToken\\[[^\\[\\]\\s]+]", message = "Expo 푸시 토큰 형식이 아닙니다.") String token
) {
}
