package com.traveltogether.member.client;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.config.KakaoProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * 카카오 로그인 API 호출 (토큰 정보 보기, 사용자 정보 가져오기).
 * 토큰이 잘못됐으면 INVALID_KAKAO_TOKEN, 카카오 쪽 장애면 EXTERNAL_API_ERROR를 던진다.
 */
@Slf4j
@Component
@EnableConfigurationProperties(KakaoProperties.class)
public class KakaoClient {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

	/** 카카오 오류 코드: 파라미터나 토큰 형식이 잘못됨 (HTTP 400) */
	private static final int INVALID_ARGUMENT_CODE = -2;

	private final KakaoProperties properties;
	private final RestClient restClient;

	public KakaoClient(KakaoProperties properties, RestClient.Builder restClientBuilder) {
		this.properties = properties;

		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		requestFactory.setReadTimeout(READ_TIMEOUT);
		this.restClient = restClientBuilder.baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
	}

	/**
	 * 토큰을 검증하고 카카오 회원번호를 반환한다.
	 * 다른 앱에서 발급된 토큰도 카카오에서는 유효하므로, 우리 앱의 토큰인지 app_id로 꼭 확인한다.
	 */
	public Long fetchKakaoId(String accessToken) {
		if (properties.appId() == null) {
			throw new IllegalStateException("KAKAO_APP_ID is not set.");
		}
		TokenInfo tokenInfo = get("/v1/user/access_token_info", accessToken, TokenInfo.class);
		if (!properties.appId().equals(tokenInfo.appId())) {
			log.warn("Kakao token from another app: app_id={}", tokenInfo.appId());
			throw new CustomException(ErrorCode.INVALID_KAKAO_TOKEN);
		}
		if (tokenInfo.id() == null) {
			log.error("Kakao token info has no id");
			throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
		}
		return tokenInfo.id();
	}

	/** 카카오 닉네임. 사용자가 닉네임 제공에 동의하지 않았으면 null */
	public String fetchNickname(String accessToken) {
		KakaoAccount account = get("/v2/user/me", accessToken, UserInfo.class).kakaoAccount();
		return account == null || account.profile() == null ? null : account.profile().nickname();
	}

	private <T> T get(String path, String accessToken, Class<T> responseType) {
		T body;
		try {
			body = restClient.get()
				.uri(path)
				.headers(headers -> headers.setBearerAuth(accessToken))
				.retrieve()
				.body(responseType);
		} catch (HttpClientErrorException exception) {
			if (isInvalidToken(exception)) {
				throw new CustomException(ErrorCode.INVALID_KAKAO_TOKEN);
			}
			log.error("Kakao API error: {} status={}", path, exception.getStatusCode().value());
			throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
		} catch (RestClientException exception) {
			log.error("Kakao API call failed: {}", path, exception);
			throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
		}
		if (body == null) {
			log.error("Kakao API returned an empty response: {}", path);
			throw new CustomException(ErrorCode.EXTERNAL_API_ERROR);
		}
		return body;
	}

	/** 401이거나 400 + 코드 -2면 토큰 문제다. 400 + 코드 -1은 카카오의 일시적 장애라 구분한다 */
	private boolean isInvalidToken(HttpClientErrorException exception) {
		int status = exception.getStatusCode().value();
		if (status != 400) {
			return status == 401;
		}
		try {
			KakaoError error = exception.getResponseBodyAs(KakaoError.class);
			return error != null && error.code() != null && error.code() == INVALID_ARGUMENT_CODE;
		} catch (RuntimeException parseFailure) {
			return false;
		}
	}

	private record TokenInfo(@JsonProperty("id") Long id, @JsonProperty("app_id") Long appId) {
	}

	private record UserInfo(@JsonProperty("kakao_account") KakaoAccount kakaoAccount) {
	}

	private record KakaoAccount(@JsonProperty("profile") Profile profile) {
	}

	private record Profile(@JsonProperty("nickname") String nickname) {
	}

	private record KakaoError(@JsonProperty("code") Integer code) {
	}
}
