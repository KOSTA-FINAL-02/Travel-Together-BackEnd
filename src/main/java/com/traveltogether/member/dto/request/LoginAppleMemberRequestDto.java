package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Apple 로그인 요청. 앱이 Apple에서 받은 인증 코드를 보낸다. 이름은 Apple이 처음 로그인할 때만 주므로 없을 수 있다 */
public record LoginAppleMemberRequestDto(
	@JsonProperty("authorization_code") @NotNull @Pattern(regexp = "[!-~]{1,1000}") String authorizationCode,
	@JsonProperty("name") @Size(max = 200) String name
) {
}
