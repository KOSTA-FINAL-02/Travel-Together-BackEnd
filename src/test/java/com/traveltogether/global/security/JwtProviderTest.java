package com.traveltogether.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.traveltogether.global.exception.CustomException;

/** JWT 발급·검증 단위 테스트 */
class JwtProviderTest {

	private final JwtProvider jwtProvider = new JwtProvider("test-secret-key-must-be-at-least-32-bytes-long!!");

	/** 발급한 토큰에서 같은 회원 id가 나온다 */
	@Test
	void createAccessTokenTest() {
		String token = jwtProvider.createAccessToken(7L);

		assertThat(jwtProvider.getMemberId(token)).isEqualTo(7L);
	}

	/** 서명을 바꾼 토큰은 거부한다 */
	@Test
	void getMemberIdWithTamperedTokenTest() {
		String token = jwtProvider.createAccessToken(7L);
		int signatureStart = token.lastIndexOf('.') + 1;
		String tampered = token.substring(0, signatureStart)
			+ (token.charAt(signatureStart) == 'A' ? 'B' : 'A') + token.substring(signatureStart + 1);

		assertThatThrownBy(() -> jwtProvider.getMemberId(tampered)).isInstanceOf(CustomException.class);
	}
}
