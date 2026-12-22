package com.traveltogether.member.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 토큰 재발급 응답. 두 토큰 모두 새 값이며, 앱은 저장해 둔 값을 둘 다 바꿔야 한다 */
public record ReissueTokenResponseDto(
	@JsonProperty("access_token") String accessToken,
	@JsonProperty("refresh_token") String refreshToken
) {

	public static ReissueTokenResponseDto of(String accessToken, String refreshToken) {
		return new ReissueTokenResponseDto(accessToken, refreshToken);
	}
}
