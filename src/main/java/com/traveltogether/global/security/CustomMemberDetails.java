package com.traveltogether.global.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** 토큰으로 인증한 회원 정보. 컨트롤러에서 @AuthenticationPrincipal로 받는다 */
public record CustomMemberDetails(Long memberId, String email) implements UserDetails {

	/** 회원 권한 구분이 없어 비워 둔다 */
	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of();
	}

	/** 토큰 인증이라 비밀번호를 담지 않는다 */
	@Override
	public String getPassword() {
		return null;
	}

	/** 사용자를 구분하는 값으로 회원 id를 쓴다 */
	@Override
	public String getUsername() {
		return String.valueOf(memberId);
	}
}
