package com.traveltogether.member.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.member.entity.Member;

public record LoginMemberResponse(
	@JsonProperty("member_id") Long memberId,
	@JsonProperty("nickname") String nickname
) {

	public static LoginMemberResponse from(Member member) {
		return new LoginMemberResponse(member.getId(), member.getNickname());
	}
}
