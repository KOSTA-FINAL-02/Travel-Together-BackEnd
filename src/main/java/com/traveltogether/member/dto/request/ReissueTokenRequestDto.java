package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;

/** 토큰 재발급 요청 */
public record ReissueTokenRequestDto(
	@JsonProperty("refresh_token") @NotBlank String refreshToken
) {
}
