package com.traveltogether.member.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.member.entity.Member;

/** 내 정보 응답: 프로필 수정 화면을 채우는 값. 아직 입력하지 않은 값은 null이다 */
public record GetMemberResponseDto(
	@JsonProperty("email") String email,
	@JsonProperty("nickname") String nickname,
	@JsonProperty("member_name") String memberName,
	@JsonProperty("bank_code") String bankCode,
	@JsonProperty("account_num") String accountNum
) {

	/** 회원 엔티티로 응답을 만든다. 비밀번호 같은 값은 담지 않는다 */
	public static GetMemberResponseDto from(Member member) {
		return new GetMemberResponseDto(member.getEmail(), member.getNickname(), member.getMemberName(),
			member.getBankCode(), member.getAccountNum());
	}
}
