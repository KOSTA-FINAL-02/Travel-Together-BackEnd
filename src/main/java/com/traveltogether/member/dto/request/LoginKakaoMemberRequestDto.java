package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 카카오 로그인 요청. 앱이 카카오 SDK에서 받은 액세스 토큰을 보낸다 */
public record LoginKakaoMemberRequestDto(
	// Authorization 헤더에 그대로 담으므로 공백·줄바꿈이 없는 ASCII만 받는다.
	@JsonProperty("access_token") @NotNull @Pattern(regexp = "[!-~]{1,1000}") String accessToken
) {
}
