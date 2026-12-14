package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;

public record LoginMemberRequest(
	@JsonProperty("email") @NotBlank String email,
	@JsonProperty("password") @NotBlank String password
) {
}
