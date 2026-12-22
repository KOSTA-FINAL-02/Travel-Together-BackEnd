package com.traveltogether.place.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** TourAPI 응답 파싱 테스트 */
class TourDetailClientTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	private static String response(String items) {
		return "{\"response\":{\"header\":{\"resultCode\":\"0000\",\"resultMsg\":\"OK\"},"
			+ "\"body\":{\"items\":" + items + ",\"numOfRows\":1,\"pageNo\":1,\"totalCount\":1}}}";
	}

	/** 항목이 배열로 오면 첫 항목의 값을 문자열로 읽는다 */
	@Test
	void parseArrayItemTest() {
		String body = response("{\"item\":[{\"contentid\":\"1608666\",\"opentimefood\":\"10:00~19:00\","
			+ "\"kidsfacility\":\"0\",\"restdatefood\":\"\"}]}");

		assertThat(TourDetailClient.parseFirstItem(jsonMapper, body))
			.containsEntry("opentimefood", "10:00~19:00")
			.containsEntry("kidsfacility", "0")
			.containsEntry("restdatefood", "");
	}

	/** 항목이 하나일 때 객체로 와도 읽는다 */
	@Test
	void parseObjectItemTest() {
		String body = response("{\"item\":{\"contentid\":\"612693\",\"overview\":\"소개글\"}}");

		assertThat(TourDetailClient.parseFirstItem(jsonMapper, body)).containsEntry("overview", "소개글");
	}

	/** 결과가 없어 items가 빈 문자열이면 null */
	@Test
	void parseNoItemTest() {
		assertThat(TourDetailClient.parseFirstItem(jsonMapper, response("\"\""))).isNull();
		assertThat(TourDetailClient.parseFirstItem(jsonMapper, response("{\"item\":[]}"))).isNull();
	}

	/** 결과 코드가 실패이거나 XML 오류, 빈 응답은 예외 */
	@Test
	void parseFailureTest() {
		String failed = "{\"response\":{\"header\":{\"resultCode\":\"0030\",\"resultMsg\":\"SERVICE KEY IS NOT REGISTERED\"}}}";

		assertThatThrownBy(() -> TourDetailClient.parseFirstItem(jsonMapper, failed))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> TourDetailClient.parseFirstItem(jsonMapper, "<OpenAPI_ServiceResponse/>"))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> TourDetailClient.parseFirstItem(jsonMapper, " "))
			.isInstanceOf(IllegalStateException.class);
	}
}
