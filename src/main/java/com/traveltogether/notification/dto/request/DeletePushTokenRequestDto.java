package com.traveltogether.notification.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;

/** 푸시 토큰 삭제 요청. 토큰이 주소와 로그에 남지 않게 본문으로 받는다 */
public record DeletePushTokenRequestDto(
	@JsonProperty("token") @NotBlank String token
) {
}
