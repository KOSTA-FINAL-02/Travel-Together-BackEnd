package com.traveltogether.notification.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.sun.net.httpserver.HttpServer;
import com.traveltogether.notification.client.ExpoPushClient.ExpoMessage;
import com.traveltogether.notification.client.ExpoPushClient.ExpoResult;
import com.traveltogether.notification.config.ExpoPushProperties;

/** Expo Push API 호출 테스트. Expo 대신 로컬 HTTP 서버가 응답한다 */
class ExpoPushClientTest {

	private HttpServer server;
	private String authorization;
	private String requestBody;

	@BeforeEach
	void setUp() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	/** 메시지를 배열로 보내고 접수 결과를 순서대로 읽는다. 액세스 토큰이 없으면 인증 헤더를 보내지 않는다 */
	@Test
	void sendTest() {
		respond("/send", 200, "{\"data\":[{\"status\":\"ok\",\"id\":\"r1\"},"
			+ "{\"status\":\"error\",\"message\":\"gone\",\"details\":{\"error\":\"DeviceNotRegistered\"}}]}");

		List<ExpoResult> tickets = client("").send(List.of(message("a"), message("b")));

		assertThat(tickets.getFirst().isOk()).isTrue();
		assertThat(tickets.getFirst().id()).isEqualTo("r1");
		assertThat(tickets.getLast().isOk()).isFalse();
		assertThat(tickets.getLast().isDeviceNotRegistered()).isTrue();
		assertThat(requestBody).startsWith("[").contains("\"to\":\"a\"", "\"title\":\"제목\"", "\"trip_id\":1");
		assertThat(authorization).isNull();
	}

	/** 액세스 토큰이 있으면 Bearer 헤더로 보낸다 */
	@Test
	void sendWithAccessTokenTest() {
		respond("/send", 200, "{\"data\":[{\"status\":\"ok\",\"id\":\"r1\"}]}");

		client("secret").send(List.of(message("a")));

		assertThat(authorization).isEqualTo("Bearer secret");
	}

	/** 요청 전체가 거부되거나 결과 수가 다르면 예외다 */
	@Test
	void sendErrorTest() {
		respond("/send", 400, "{\"errors\":[{\"code\":\"VALIDATION_ERROR\"}]}");
		assertThatThrownBy(() -> client("").send(List.of(message("a")))).isInstanceOf(RestClientException.class);

		server.removeContext("/send");
		respond("/send", 200, "{\"data\":[]}");
		assertThatThrownBy(() -> client("").send(List.of(message("a")))).isInstanceOf(RestClientException.class);
	}

	/** 최종 결과를 접수 id로 찾는다 */
	@Test
	void getReceiptsTest() {
		respond("/getReceipts", 200, "{\"data\":{\"r1\":{\"status\":\"ok\"}}}");

		Map<String, ExpoResult> receipts = client("").getReceipts(List.of("r1", "r2"));

		assertThat(receipts).containsOnlyKeys("r1");
		assertThat(receipts.get("r1").isOk()).isTrue();
		assertThat(requestBody).isEqualTo("{\"ids\":[\"r1\",\"r2\"]}");
	}

	private ExpoMessage message(String token) {
		return new ExpoMessage(token, "제목", "내용", Map.of("trip_id", 1), "default");
	}

	private ExpoPushClient client(String accessToken) {
		String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
		return new ExpoPushClient(new ExpoPushProperties(baseUrl, accessToken), RestClient.builder());
	}

	private void respond(String path, int status, String body) {
		server.createContext(path, exchange -> {
			authorization = exchange.getRequestHeaders().getFirst("Authorization");
			requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
			exchange.sendResponseHeaders(status, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
	}
}
