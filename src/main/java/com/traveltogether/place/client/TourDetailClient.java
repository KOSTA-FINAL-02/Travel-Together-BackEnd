package com.traveltogether.place.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import com.traveltogether.place.config.TourDetailProperties;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 장소 상세 화면용 TourAPI 실시간 호출 (detailCommon2, detailIntro2).
 * 수집용 ingest 클라이언트와 별개이고, 사용자를 기다리게 하므로 제한 시간을 짧게 둔다.
 * 실패하면 예외를 던지고, 어떻게 넘길지는 호출하는 쪽이 정한다.
 */
@Slf4j
@Component
@EnableConfigurationProperties(TourDetailProperties.class)
public class TourDetailClient {

	private static final String SUCCESS_CODE = "0000";
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

	private final TourDetailProperties properties;
	private final RestClient restClient;
	private final JsonMapper jsonMapper;

	public TourDetailClient(TourDetailProperties properties, RestClient.Builder restClientBuilder,
		JsonMapper jsonMapper) {
		this.properties = properties;
		this.jsonMapper = jsonMapper;

		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		requestFactory.setReadTimeout(READ_TIMEOUT);
		this.restClient = restClientBuilder.requestFactory(requestFactory).build();
	}

	/** detailCommon2의 overview. 항목이 없으면 null */
	public String fetchOverview(String contentId) {
		Map<String, String> item = fetchFirstItem("/detailCommon2", contentId, null);
		return item == null ? null : item.get("overview");
	}

	/** detailIntro2의 항목 하나 (카테고리마다 키가 다르다). 항목이 없으면 null */
	public Map<String, String> fetchIntro(String contentId, String contentTypeId) {
		return fetchFirstItem("/detailIntro2", contentId, contentTypeId);
	}

	private Map<String, String> fetchFirstItem(String path, String contentId, String contentTypeId) {
		if (properties.serviceKey() == null || properties.serviceKey().isBlank()) {
			throw new IllegalStateException("TOUR_API_SERVICE_KEY is not set.");
		}

		// 서비스 키에 + / = 가 있어 URI 변수로 넘겨 엄격하게 인코딩한다
		UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(properties.baseUrl())
			.path(path)
			.queryParam("serviceKey", "{serviceKey}")
			.queryParam("MobileOS", "{mobileOs}")
			.queryParam("MobileApp", "{mobileApp}")
			.queryParam("_type", "json")
			.queryParam("contentId", "{contentId}");
		Map<String, String> variables = new LinkedHashMap<>();
		variables.put("serviceKey", properties.serviceKey());
		variables.put("mobileOs", properties.mobileOs());
		variables.put("mobileApp", properties.mobileApp());
		variables.put("contentId", contentId);
		if (contentTypeId != null) {
			builder.queryParam("contentTypeId", "{contentTypeId}");
			variables.put("contentTypeId", contentTypeId);
		}
		URI uri = builder.encode().buildAndExpand(variables).toUri();

		log.info("TourAPI call: {} contentId={}", path, contentId);
		String body = restClient.get().uri(uri).retrieve().body(String.class);
		return parseFirstItem(jsonMapper, body);
	}

	/**
	 * 응답에서 첫 항목을 뽑는다. 항목이 하나면 배열이 아닌 객체로, 없으면 빈 문자열로 온다.
	 * 키 이름은 카테고리마다 달라 그대로 문자열 맵에 담는다.
	 */
	static Map<String, String> parseFirstItem(JsonMapper jsonMapper, String body) {
		if (body == null || body.isBlank()) {
			throw new IllegalStateException("TourAPI returned an empty response.");
		}
		// 잘못된 키 같은 오류는 _type=json이어도 XML로 온다
		if (body.stripLeading().startsWith("<")) {
			throw new IllegalStateException("TourAPI error (XML).");
		}

		JsonNode response = jsonMapper.readTree(body).path("response");
		String resultCode = response.path("header").path("resultCode").asString("");
		if (!SUCCESS_CODE.equals(resultCode)) {
			throw new IllegalStateException("TourAPI error: " + resultCode);
		}

		JsonNode item = response.path("body").path("items").path("item");
		JsonNode first = item.isArray() ? item.path(0) : item;
		if (!first.isObject()) {
			return null;
		}

		Map<String, String> fields = new LinkedHashMap<>();
		first.properties().forEach(entry -> fields.put(entry.getKey(), entry.getValue().asString("")));
		return fields;
	}
}
