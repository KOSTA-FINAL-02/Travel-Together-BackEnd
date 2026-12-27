package com.traveltogether.member.dto.response;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.entity.MemberBlock;

/** 내가 차단한 회원 한 명. created_at은 차단한 시각이다 */
public record GetMemberBlockResponseDto(
	@JsonProperty("member_id") Long memberId,
	@JsonProperty("nickname") String nickname,
	@JsonProperty("created_at") LocalDateTime createdAt
) {

	public static GetMemberBlockResponseDto from(MemberBlock memberBlock) {
		Member blockedMember = memberBlock.getBlockedMember();
		return new GetMemberBlockResponseDto(blockedMember.getId(), blockedMember.getNickname(),
			memberBlock.getCreatedAt());
	}
}
