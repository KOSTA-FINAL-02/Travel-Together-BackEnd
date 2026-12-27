package com.traveltogether.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotNull;

/** 차단 요청. member_id는 차단할 회원이다 */
public record CreateMemberBlockRequestDto(
	@JsonProperty("member_id") @NotNull(message = "차단할 회원을 골라 주세요.") Long memberId
) {
}
