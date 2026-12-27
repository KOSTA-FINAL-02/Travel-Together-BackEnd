package com.traveltogether.member.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.client.AppleClient.AppleAccount;
import com.traveltogether.member.config.AppleProperties;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import tools.jackson.databind.json.JsonMapper;

/** Apple API 호출 테스트. Apple 대신 로컬 HTTP 서버가 응답하고, 키는 테스트마다 새로 만든다 */
class AppleClientTest {

	private static final String CLIENT_ID = "com.test.app";

	private HttpServer server;
	private KeyPair keyPair;
	private Map<String, String> form;

	@BeforeEach
	void setUp() throws Exception {
		KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
		generator.initialize(new ECGenParameterSpec("secp256r1"));
		keyPair = generator.generateKeyPair();
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	/** 코드를 보내 Apple 회원번호와 리프레시 토큰을 받는다. 네이티브 앱의 코드라 redirect_uri는 보내지 않는다 */
	@Test
	void fetchAccountTest() {
		respond("/auth/token", 200, tokenBody("{\"sub\":\"001.abc\",\"email\":\"a@test.com\"}"));

		assertThat(client().fetchAccount("code+/=")).isEqualTo(new AppleAccount("001.abc", "refresh"));
		assertThat(form).containsEntry("grant_type", "authorization_code")
			.containsEntry("code", "code+/=")
			.containsEntry("client_id", CLIENT_ID)
			.doesNotContainKey("redirect_uri");
	}

	/** client_secret은 Apple이 정한 값을 담고 ES256으로 서명한다 */
	@Test
	void clientSecretTest() {
		respond("/auth/token", 200, tokenBody("{\"sub\":\"001.abc\"}"));
		client().fetchAccount("code");

		Jws<Claims> secret = Jwts.parser().verifyWith(keyPair.getPublic()).build()
			.parseSignedClaims(form.get("client_secret"));

		assertThat(secret.getHeader().getAlgorithm()).isEqualTo("ES256");
		assertThat(secret.getHeader().getKeyId()).isEqualTo("KEY1234567");
		assertThat(secret.getPayload().getIssuer()).isEqualTo("TEAM123456");
		assertThat(secret.getPayload().getSubject()).isEqualTo(CLIENT_ID);
		assertThat(secret.getPayload().getExpiration()).isAfter(secret.getPayload().getIssuedAt());
		// aud는 배열이 아니라 문자열이어야 한다
		String payload = new String(Base64.getUrlDecoder().decode(form.get("client_secret").split("\\.")[1]),
			StandardCharsets.UTF_8);
		assertThat(payload).contains("\"aud\":\"https://appleid.apple.com\"");
	}

	/** 만료됐거나 이미 쓴 코드 */
	@Test
	void fetchAccountInvalidCodeTest() {
		respond("/auth/token", 400, "{\"error\":\"invalid_grant\"}");

		assertError(ErrorCode.INVALID_APPLE_CODE);
	}

	/** 서버 설정 문제(invalid_client), Apple 장애, 회원번호가 없는 응답은 사용자의 로그인 정보 문제로 보지 않는다 */
	@Test
	void fetchAccountServerErrorTest() {
		respond("/auth/token", 400, "{\"error\":\"invalid_client\"}");
		assertError(ErrorCode.EXTERNAL_API_ERROR);

		respond("/auth/token", 503, "");
		assertError(ErrorCode.EXTERNAL_API_ERROR);

		respond("/auth/token", 200, "{}");
		assertError(ErrorCode.EXTERNAL_API_ERROR);

		respond("/auth/token", 200, tokenBody("{}"));
		assertError(ErrorCode.EXTERNAL_API_ERROR);

		respond("/auth/token", 200, "{\"id_token\":\"broken\",\"refresh_token\":\"refresh\"}");
		assertError(ErrorCode.EXTERNAL_API_ERROR);
	}

	/** 키를 설정하지 않았거나 잘못 넣으면 Apple을 부르지 않고, 에러에 키를 담지 않는다 */
	@Test
	void fetchAccountWithoutKeyTest() {
		assertThatThrownBy(() -> client("").fetchAccount("code")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> client("bm90LWEta2V5").fetchAccount("code"))
			.isInstanceOf(IllegalStateException.class)
			.hasNoCause()
			.hasMessageNotContaining("bm90LWEta2V5");
	}

	/** 연결 끊기. Apple은 본문 없이 200을 준다 */
	@Test
	void revokeTokenTest() {
		respond("/auth/revoke", 200, "");

		assertThatCode(() -> client().revokeToken("refresh")).doesNotThrowAnyException();
		assertThat(form).containsEntry("token", "refresh")
			.containsEntry("token_type_hint", "refresh_token")
			.containsEntry("client_id", CLIENT_ID)
			.containsKey("client_secret");
	}

	private void assertError(ErrorCode errorCode) {
		assertThatThrownBy(() -> client().fetchAccount("code"))
			.isInstanceOfSatisfying(CustomException.class,
				exception -> assertThat(exception.getErrorCode()).isEqualTo(errorCode));
	}

	private String tokenBody(String idTokenPayload) {
		String payload = Base64.getUrlEncoder().withoutPadding()
			.encodeToString(idTokenPayload.getBytes(StandardCharsets.UTF_8));
		return "{\"access_token\":\"access\",\"refresh_token\":\"refresh\",\"id_token\":\"header." + payload + ".sign\"}";
	}

	private AppleClient client() {
		return client(Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded()));
	}

	private AppleClient client(String privateKey) {
		String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
		return new AppleClient(new AppleProperties(baseUrl, CLIENT_ID, "TEAM123456", "KEY1234567", privateKey),
			JsonMapper.builder().build(), RestClient.builder());
	}

	/** 경로 하나의 응답을 정한다. 다시 부르면 바꾼다 */
	private void respond(String path, int status, String body) {
		try {
			server.removeContext(path);
		} catch (IllegalArgumentException notRegistered) {
			// 처음 정하는 경로
		}
		server.createContext(path, exchange -> {
			form = readForm(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
			exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
			if (bytes.length > 0) {
				exchange.getResponseBody().write(bytes);
			}
			exchange.close();
		});
	}

	private Map<String, String> readForm(String body) {
		Map<String, String> values = new HashMap<>();
		for (String pair : body.split("&")) {
			String[] parts = pair.split("=", 2);
			values.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
		}
		return values;
	}
}
