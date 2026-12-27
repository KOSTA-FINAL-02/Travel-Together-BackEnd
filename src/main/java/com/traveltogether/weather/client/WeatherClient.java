package com.traveltogether.weather.client;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import com.traveltogether.weather.config.WeatherProperties;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 기상청 단기예보 조회 (getVilageFcst). 실패하면 예외를 던지고, 어떻게 넘길지는 호출하는 쪽이 정한다 */
@Component
@EnableConfigurationProperties(WeatherProperties.class)
public class WeatherClient {

	private static final String SUCCESS_CODE = "00";
	/** 11시 발표는 11시 10분쯤 나오고 글피까지 들어 있다 */
	private static final String BASE_TIME = "1100";
	/** 한 번의 발표(약 950줄)를 한 페이지로 받는다 */
	private static final int NUM_OF_ROWS = 1500;

	private final WeatherProperties properties;
	private final RestClient restClient;
	private final JsonMapper jsonMapper;

	public WeatherClient(WeatherProperties properties, RestClient.Builder restClientBuilder, JsonMapper jsonMapper) {
		this.properties = properties;
		this.restClient = restClientBuilder.build();
		this.jsonMapper = jsonMapper;
	}

	/** baseDate 11시에 발표한 예보 중 date 하루치. 예보 시각("0900")별로 항목 코드(POP, PCP 등)와 값을 담는다 */
	public Map<String, Map<String, String>> fetchForecast(WeatherGrid grid, LocalDate baseDate, LocalDate date) {
		if (properties.serviceKey() == null || properties.serviceKey().isBlank()) {
			throw new IllegalStateException("WEATHER_API_KEY is not set.");
		}

		// 서비스 키에 + / = 가 있어 URI 변수로 넘겨 엄격하게 인코딩한다
		URI uri = UriComponentsBuilder.fromUriString(properties.baseUrl())
			.path("/getVilageFcst")
			.queryParam("serviceKey", "{serviceKey}")
			.queryParam("pageNo", 1)
			.queryParam("numOfRows", NUM_OF_ROWS)
			.queryParam("dataType", "JSON")
			.queryParam("base_date", baseDate.format(DateTimeFormatter.BASIC_ISO_DATE))
			.queryParam("base_time", BASE_TIME)
			.queryParam("nx", grid.nx())
			.queryParam("ny", grid.ny())
			.encode()
			.buildAndExpand(Map.of("serviceKey", properties.serviceKey()))
			.toUri();
		return parse(restClient.get().uri(uri).retrieve().body(String.class), date);
	}

	private Map<String, Map<String, String>> parse(String body, LocalDate date) {
		// 잘못된 키 같은 오류는 dataType=JSON이어도 XML로 온다
		if (body == null || !body.stripLeading().startsWith("{")) {
			throw new IllegalStateException("Weather API error (not JSON).");
		}
		JsonNode response = jsonMapper.readTree(body).path("response");
		String resultCode = response.path("header").path("resultCode").asString("");
		if (!SUCCESS_CODE.equals(resultCode)) {
			throw new IllegalStateException("Weather API error: " + resultCode);
		}

		String forecastDate = date.format(DateTimeFormatter.BASIC_ISO_DATE);
		Map<String, Map<String, String>> forecast = new TreeMap<>();
		for (JsonNode item : response.path("body").path("items").path("item")) {
			if (forecastDate.equals(item.path("fcstDate").asString(""))) {
				forecast.computeIfAbsent(item.path("fcstTime").asString(""), time -> new TreeMap<>())
					.put(item.path("category").asString(""), item.path("fcstValue").asString(""));
			}
		}
		return forecast;
	}
}
