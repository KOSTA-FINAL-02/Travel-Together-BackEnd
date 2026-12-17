package com.traveltogether.global.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** JWT 액세스 토큰 발급과 검증 */
@Component
public class JwtProvider {

	// ponytail: 만료 1시간 고정, 갱신 토큰 없음. 재로그인으로 대응. 필요해지면 refresh 토큰 추가.
	private static final long ACCESS_TOKEN_VALID_MS = 60L * 60 * 1000;

	private static final String EMAIL_CLAIM = "email";

	private final SecretKey secretKey;

	/** JWT_SECRET은 HS256 기준 32바이트 이상이어야 한다. 짧으면 기동 시 WeakKeyException이 난다. */
	public JwtProvider(@Value("${jwt.secret}") String secret) {
		this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
	}

	/** 회원 id와 이메일을 담은 액세스 토큰을 발급한다. 토큰 내용은 누구나 읽을 수 있으니 비밀 값은 넣지 않는다 */
	public String createAccessToken(Long memberId, String email) {
		Date now = new Date();
		return Jwts.builder()
			.subject(String.valueOf(memberId))
			.claim(EMAIL_CLAIM, email)
			.issuedAt(now)
			.expiration(new Date(now.getTime() + ACCESS_TOKEN_VALID_MS))
			.signWith(secretKey)
			.compact();
	}

	/** 토큰의 서명과 만료를 검증하고 담긴 회원 정보를 꺼낸다. 유효하지 않으면 UNAUTHORIZED */
	public CustomMemberDetails parseAccessToken(String token) {
		try {
			Claims claims = Jwts.parser()
				.verifyWith(secretKey)
				.build()
				.parseSignedClaims(token)
				.getPayload();
			return new CustomMemberDetails(Long.valueOf(claims.getSubject()), claims.get(EMAIL_CLAIM, String.class));
		} catch (JwtException | IllegalArgumentException exception) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
	}
}
