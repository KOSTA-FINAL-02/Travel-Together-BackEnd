package com.traveltogether.member.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.member.entity.Member;

public record LoginMemberResponseDto(
	@JsonProperty("member_id") Long memberId,
	@JsonProperty("nickname") String nickname,
	@JsonProperty("access_token") String accessToken
) {

	public static LoginMemberResponseDto of(Member member, String accessToken) {
		return new LoginMemberResponseDto(member.getId(), member.getNickname(), accessToken);
	}
}
