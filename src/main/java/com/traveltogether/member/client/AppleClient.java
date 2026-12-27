package com.traveltogether.member.client;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.config.AppleProperties;

import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Apple 로그인 API 호출 (인증 코드 확인, 연결 끊기).
 * 코드가 잘못됐으면 INVALID_APPLE_CODE, Apple 쪽 장애나 서버 설정 문제면 EXTERNAL_API_ERROR를 던진다.
 */
@Slf4j
@Component
@EnableConfigurationProperties(AppleProperties.class)
public class AppleClient {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

	/** 요청할 때마다 새로 만들므로 짧게 둔다 (Apple의 최대는 약 6개월) */
	private static final Duration CLIENT_SECRET_VALID = Duration.ofMinutes(5);
	private static final String AUDIENCE = "https://appleid.apple.com";

	/** Apple 오류 코드: 인증 코드가 만료됐거나 이미 쓰임 */
	private static final String INVALID_GRANT = "invalid_grant";

	private final AppleProperties properties;
	private final JsonMapper jsonMapper;
	private final RestClient restClient;

	public AppleClient(AppleProperties properties, JsonMapper jsonMapper, RestClient.Builder restClientBuilder) {
		this.properties = properties;
		this.jsonMapper = jsonMapper;

		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		requestFactory.setReadTimeout(READ_TIMEOUT);
		this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
	}

	/**
	 * 인증 코드를 확인하고 Apple 회원을 반환한다. 코드는 한 번만 쓸 수 있다.
	 * 우리 앱에 발급된 코드가 아니면 Apple이 거절하고, 응답은 Apple에서 HTTPS로 바로 받으므로 id_token의 서명은 따로 확인하지 않는다.
	 */
	public AppleAccount fetchAccount(String authorizationCode) {
		MultiValueMap<String, String> form = createForm();
		form.add("grant_type", "authorization_code");
		form.add("code", authorizationCode);

		TokenResponse response;
		try {
			response = restClient.post()
				.uri("/auth/token")
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.retrieve()
				.body(TokenResponse.class);
		} catch (HttpClientErrorException exception) {
			String error = readError(exception);
			if (INVALID_GRANT.equals(error)) {
				throw new CustomException(ErrorCode.INVALID_APPLE_CODE);
			}
			// invalid_client면 팀 ID·키 ID·비밀 키·번들 ID 설정을 확인한다
			log.error("Apple API error: /auth/token status={} error={}", exception.getStatusCode().value(), error);
			throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
		} catch (RestClientException exception) {
			log.error("Apple API call failed: /auth/token", exception);
			throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
		}
		if (response == null || response.idToken() == null || response.refreshToken() == null) {
			log.error("Apple token response has no id_token or refresh_token");
			throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
		}
		return new AppleAccount(readSubject(response.idToken()), response.refreshToken());
	}

	/** 회원의 Apple 계정과 우리 앱의 연결을 끊는다. 이미 끊긴 토큰이어도 성공이다 */
	public void revokeToken(String refreshToken) {
		MultiValueMap<String, String> form = createForm();
		form.add("token", refreshToken);
		form.add("token_type_hint", "refresh_token");
		restClient.post()
			.uri("/auth/revoke")
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body(form)
			.retrieve()
			.toBodilessEntity();
	}

	private MultiValueMap<String, String> createForm() {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("client_id", properties.clientId());
		form.add("client_secret", createClientSecret());
		return form;
	}

	/** Apple에 우리 서버임을 증명하는 JWT. 비밀 키로 서명한다 */
	private String createClientSecret() {
		if (!StringUtils.hasText(properties.teamId()) || !StringUtils.hasText(properties.keyId())
			|| !StringUtils.hasText(properties.privateKey())) {
			throw new IllegalStateException("APPLE_TEAM_ID, APPLE_KEY_ID or APPLE_PRIVATE_KEY is not set.");
		}
		Date now = new Date();
		return Jwts.builder()
			.header().keyId(properties.keyId()).and()
			.issuer(properties.teamId())
			.issuedAt(now)
			.expiration(new Date(now.getTime() + CLIENT_SECRET_VALID.toMillis()))
			// Apple 문서대로 문자열 하나로 보낸다. add()나 claim()은 배열로 만든다
			.audience().single(AUDIENCE)
			.subject(properties.clientId())
			.signWith(readPrivateKey(), Jwts.SIG.ES256)
			.compact();
	}

	private PrivateKey readPrivateKey() {
		try {
			byte[] key = Base64.getDecoder().decode(properties.privateKey().strip());
			return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(key));
		} catch (IllegalArgumentException | GeneralSecurityException exception) {
			// 원인 메시지에 키의 일부가 담길 수 있어 붙이지 않는다
			throw new IllegalStateException("APPLE_PRIVATE_KEY is not a valid .p8 key.");
		}
	}

	/** id_token에서 Apple 회원번호(sub)를 꺼낸다 */
	private String readSubject(String idToken) {
		try {
			String payload = new String(Base64.getUrlDecoder().decode(idToken.split("\\.")[1]), StandardCharsets.UTF_8);
			String subject = jsonMapper.readValue(payload, IdToken.class).sub();
			if (StringUtils.hasText(subject)) {
				return subject;
			}
		} catch (IllegalArgumentException | ArrayIndexOutOfBoundsException | JacksonException exception) {
			// 아래에서 같은 에러로 처리한다. id_token은 개인정보라 남기지 않는다
		}
		log.error("Apple id_token has no subject");
		throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
	}

	private String readError(HttpClientErrorException exception) {
		try {
			AppleError error = exception.getResponseBodyAs(AppleError.class);
			return error == null ? null : error.error();
		} catch (RuntimeException parseFailure) {
			return null;
		}
	}

	/** Apple 회원번호와, 탈퇴할 때 연결을 끊는 데 쓰는 리프레시 토큰 */
	public record AppleAccount(String appleId, String refreshToken) {
	}

	private record TokenResponse(@JsonProperty("id_token") String idToken,
		@JsonProperty("refresh_token") String refreshToken) {
	}

	private record IdToken(@JsonProperty("sub") String sub) {
	}

	private record AppleError(@JsonProperty("error") String error) {
	}
}
