package com.traveltogether.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.traveltogether.global.exception.CustomException;

class JwtProviderTest {

	private final JwtProvider jwtProvider = new JwtProvider("test-secret-key-must-be-at-least-32-bytes-long!!");

	@Test
	void createAccessTokenTest() {
		String token = jwtProvider.createAccessToken(7L);

		assertThat(jwtProvider.getMemberId(token)).isEqualTo(7L);
	}

	@Test
	void getMemberIdWithTamperedTokenTest() {
		String token = jwtProvider.createAccessToken(7L);
		String tampered = token.substring(0, token.length() - 2) + (token.endsWith("A") ? "B" : "A");

		assertThatThrownBy(() -> jwtProvider.getMemberId(tampered)).isInstanceOf(CustomException.class);
	}
}
