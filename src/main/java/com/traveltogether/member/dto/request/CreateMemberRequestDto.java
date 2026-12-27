package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.global.validation.NoProfanity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 회원가입 요청 */
public record CreateMemberRequestDto(
	@JsonProperty("email") @NotBlank @Email @Size(max = 254) String email,
	// 공백 없는 ASCII 8~20자. (BCrypt는 72바이트까지만 처리한다.)
	@JsonProperty("password") @NotNull @Pattern(regexp = "[!-~]{8,20}") String password,
	@JsonProperty("nickname") @NotBlank @Size(max = 20) @NoProfanity String nickname
) {
}
