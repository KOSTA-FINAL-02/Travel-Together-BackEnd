package com.traveltogether.weather.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;
import com.traveltogether.weather.config.WeatherProperties;

import tools.jackson.databind.json.JsonMapper;

/** 단기예보 호출 테스트. 기상청 대신 로컬 HTTP 서버가 응답한다 */
class WeatherClientTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

	private HttpServer server;
	private String query;

	@BeforeEach
	void setUp() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	/** 그 날짜의 예보만 시각별로 묶고, 서비스 키는 인코딩해 보낸다 */
	@Test
	void fetchForecastTest() {
		respond("""
			{"response":{"header":{"resultCode":"00"},"body":{"items":{"item":[
			{"category":"POP","fcstDate":"20261227","fcstTime":"0900","fcstValue":"60"},
			{"category":"PCP","fcstDate":"20261227","fcstTime":"0900","fcstValue":"3.0mm"},
			{"category":"POP","fcstDate":"20261228","fcstTime":"0900","fcstValue":"10"}]}}}}""");

		assertThat(client().fetchForecast(new WeatherGrid(60, 127), TODAY, TODAY.plusDays(2)))
			.containsExactly(Map.entry("0900", Map.of("POP", "60", "PCP", "3.0mm")));
		assertThat(query).contains("serviceKey=a%2Bb%3D", "base_date=20261225", "base_time=1700", "nx=60", "ny=127");
	}

	/** 오류 코드나 XML 오류는 예외로 알린다 */
	@Test
	void fetchForecastErrorTest() {
		respond("{\"response\":{\"header\":{\"resultCode\":\"03\"}}}");
		assertThatThrownBy(() -> client().fetchForecast(new WeatherGrid(60, 127), TODAY, TODAY))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("03");

		server.removeContext("/getVilageFcst");
		respond("<OpenAPI_ServiceResponse/>");
		assertThatThrownBy(() -> client().fetchForecast(new WeatherGrid(60, 127), TODAY, TODAY))
			.isInstanceOf(IllegalStateException.class);
	}

	/** 서울 종로와 부산의 격자 */
	@Test
	void weatherGridTest() {
		assertThat(WeatherGrid.from(new BigDecimal("126.9893"), new BigDecimal("37.5798")))
			.isEqualTo(new WeatherGrid(60, 127));
		assertThat(WeatherGrid.from(new BigDecimal("129.0756"), new BigDecimal("35.1796")))
			.isEqualTo(new WeatherGrid(98, 76));
	}

	private WeatherClient client() {
		return new WeatherClient(new WeatherProperties("http://127.0.0.1:" + server.getAddress().getPort(), "a+b="),
			RestClient.builder(), JsonMapper.builder().build());
	}

	private void respond(String body) {
		server.createContext("/getVilageFcst", exchange -> {
			query = exchange.getRequestURI().getRawQuery();
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
			exchange.sendResponseHeaders(200, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
	}
}
