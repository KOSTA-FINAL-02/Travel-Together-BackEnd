package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;

/** 로그아웃 요청. 이 기기의 리프레시 토큰을 보낸다 */
public record LogoutMemberRequestDto(
	@JsonProperty("refresh_token") @NotBlank String refreshToken
) {
}
