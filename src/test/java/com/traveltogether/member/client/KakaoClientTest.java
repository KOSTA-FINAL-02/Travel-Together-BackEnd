package com.traveltogether.member.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.config.KakaoProperties;

/** 카카오 API 호출 테스트. 카카오 대신 로컬 HTTP 서버가 응답한다 */
class KakaoClientTest {

	private static final Long APP_ID = 100L;

	private HttpServer server;
	private String authorization;

	@BeforeEach
	void setUp() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	/** 우리 앱의 토큰이면 회원번호를 주고, 토큰은 Bearer 헤더로 보낸다 */
	@Test
	void fetchKakaoIdTest() {
		respond("/v1/user/access_token_info", 200, "{\"id\":12345,\"expires_in\":7199,\"app_id\":100}");

		assertThat(client(APP_ID).fetchKakaoId("token")).isEqualTo(12345L);
		assertThat(authorization).isEqualTo("Bearer token");
	}

	/** 다른 앱에서 발급된 토큰은 거부한다 */
	@Test
	void fetchKakaoIdOtherAppTest() {
		respond("/v1/user/access_token_info", 200, "{\"id\":12345,\"expires_in\":7199,\"app_id\":999}");

		assertKakaoIdError(ErrorCode.INVALID_KAKAO_TOKEN);
	}

	/** 만료되거나 잘못된 토큰(401) */
	@Test
	void fetchKakaoIdUnauthorizedTest() {
		respond("/v1/user/access_token_info", 401, "{\"msg\":\"invalid\",\"code\":-401}");

		assertKakaoIdError(ErrorCode.INVALID_KAKAO_TOKEN);
	}

	/** 형식이 잘못된 토큰(400, -2) */
	@Test
	void fetchKakaoIdMalformedTokenTest() {
		respond("/v1/user/access_token_info", 400, "{\"msg\":\"malformed\",\"code\":-2}");

		assertKakaoIdError(ErrorCode.INVALID_KAKAO_TOKEN);
	}

	/** 카카오의 일시적 장애(400, -1)와 5xx는 토큰 문제로 보지 않는다 */
	@Test
	void fetchKakaoIdServerErrorTest() {
		respond("/v1/user/access_token_info", 400, "{\"msg\":\"internal\",\"code\":-1}");
		assertKakaoIdError(ErrorCode.EXTERNAL_API_ERROR);

		server.removeContext("/v1/user/access_token_info");
		respond("/v1/user/access_token_info", 503, "");
		assertKakaoIdError(ErrorCode.EXTERNAL_API_ERROR);
	}

	/** 앱 ID를 설정하지 않으면 검증 없이 통과시키지 않는다 */
	@Test
	void fetchKakaoIdWithoutAppIdTest() {
		assertThatThrownBy(() -> client(null).fetchKakaoId("token")).isInstanceOf(IllegalStateException.class);
	}

	/** 닉네임을 꺼내고, 동의하지 않아 없으면 null */
	@Test
	void fetchNicknameTest() {
		respond("/v2/user/me", 200,
			"{\"id\":12345,\"kakao_account\":{\"profile\":{\"nickname\":\"지민\"}}}");
		assertThat(client(APP_ID).fetchNickname("token")).isEqualTo("지민");

		server.removeContext("/v2/user/me");
		respond("/v2/user/me", 200, "{\"id\":12345}");
		assertThat(client(APP_ID).fetchNickname("token")).isNull();
	}

	private void assertKakaoIdError(ErrorCode errorCode) {
		assertThatThrownBy(() -> client(APP_ID).fetchKakaoId("token"))
			.isInstanceOfSatisfying(CustomException.class,
				exception -> assertThat(exception.getErrorCode()).isEqualTo(errorCode));
	}

	private KakaoClient client(Long appId) {
		String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
		return new KakaoClient(new KakaoProperties(baseUrl, appId), RestClient.builder());
	}

	/** 경로 하나의 응답을 정한다 */
	private void respond(String path, int status, String body) {
		server.createContext(path, exchange -> {
			authorization = exchange.getRequestHeaders().getFirst("Authorization");
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
			exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
	}
}
