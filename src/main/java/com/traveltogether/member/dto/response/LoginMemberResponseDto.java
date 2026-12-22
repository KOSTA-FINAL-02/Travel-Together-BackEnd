package com.traveltogether.member.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.member.entity.Member;

/** 로그인 응답: 회원 id, 닉네임, 액세스 토큰, 리프레시 토큰 */
public record LoginMemberResponseDto(
	@JsonProperty("member_id") Long memberId,
	@JsonProperty("nickname") String nickname,
	@JsonProperty("access_token") String accessToken,
	@JsonProperty("refresh_token") String refreshToken
) {

	/** 회원 엔티티와 발급한 토큰으로 응답을 만든다. 비밀번호 같은 값은 담지 않는다 */
	public static LoginMemberResponseDto of(Member member, String accessToken, String refreshToken) {
		return new LoginMemberResponseDto(member.getId(), member.getNickname(), accessToken, refreshToken);
	}
}
