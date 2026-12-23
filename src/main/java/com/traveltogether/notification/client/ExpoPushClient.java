package com.traveltogether.notification.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.notification.config.ExpoPushProperties;

/** Expo Push API 호출. 실패하면 RestClientException을 던지고, 처리는 부르는 쪽이 정한다 */
@Component
@EnableConfigurationProperties(ExpoPushProperties.class)
public class ExpoPushClient {

	/** Expo가 정한 한 번에 보낼 수 있는 최대 개수 */
	public static final int MAX_MESSAGES = 100;
	/** Expo가 정한 한 번에 확인할 수 있는 최대 결과 개수 */
	public static final int MAX_RECEIPTS = 1000;

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

	private final RestClient restClient;

	public ExpoPushClient(ExpoPushProperties properties, RestClient.Builder restClientBuilder) {
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		requestFactory.setReadTimeout(READ_TIMEOUT);
		RestClient.Builder builder = restClientBuilder.baseUrl(properties.baseUrl()).requestFactory(requestFactory);
		if (StringUtils.hasText(properties.accessToken())) {
			builder.defaultHeaders(headers -> headers.setBearerAuth(properties.accessToken()));
		}
		this.restClient = builder.build();
	}

	/** 최대 100건을 보낸다. 결과는 보낸 순서와 같다 */
	public List<ExpoResult> send(List<ExpoMessage> messages) {
		SendResponse response = post("/send", messages, SendResponse.class);
		if (response == null || response.data() == null || response.data().size() != messages.size()) {
			throw new RestClientException("Expo push returned an unexpected number of tickets");
		}
		return response.data();
	}

	/** 접수 id(최대 1000개)의 최종 결과. 아직 결과가 없는 id는 빠진다 */
	public Map<String, ExpoResult> getReceipts(List<String> ids) {
		ReceiptResponse response = post("/getReceipts", Map.of("ids", ids), ReceiptResponse.class);
		if (response == null || response.data() == null) {
			throw new RestClientException("Expo push returned no receipts");
		}
		return response.data();
	}

	private <T> T post(String path, Object body, Class<T> responseType) {
		return restClient.post()
			.uri(path)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON)
			.body(body)
			.retrieve()
			.body(responseType);
	}

	/** 기기 하나에 보낼 푸시. sound가 default면 기기의 기본 알림음이 난다 */
	public record ExpoMessage(
		@JsonProperty("to") String to,
		@JsonProperty("title") String title,
		@JsonProperty("body") String body,
		@JsonProperty("data") Map<String, Object> data,
		@JsonProperty("sound") String sound
	) {
	}

	/** 접수 결과(ticket)와 최종 결과(receipt). 성공한 접수에만 id가 있다 */
	public record ExpoResult(
		@JsonProperty("status") String status,
		@JsonProperty("id") String id,
		@JsonProperty("message") String message,
		@JsonProperty("details") Details details
	) {

		private static final String OK = "ok";
		private static final String DEVICE_NOT_REGISTERED = "DeviceNotRegistered";

		public boolean isOk() {
			return OK.equals(status);
		}

		/** 앱이 삭제됐거나 알림 권한이 꺼져 더 보낼 수 없는 기기 */
		public boolean isDeviceNotRegistered() {
			return DEVICE_NOT_REGISTERED.equals(error());
		}

		public String error() {
			return details == null ? null : details.error();
		}
	}

	public record Details(@JsonProperty("error") String error) {
	}

	private record SendResponse(@JsonProperty("data") List<ExpoResult> data) {
	}

	private record ReceiptResponse(@JsonProperty("data") Map<String, ExpoResult> data) {
	}
}
