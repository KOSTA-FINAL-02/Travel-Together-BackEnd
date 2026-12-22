package com.traveltogether.expense.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import tools.jackson.databind.json.JsonMapper;

/** 지출 등록 요청 검증 테스트. JSON을 읽어 검증까지 거친 결과가 통과인지 거절인지 확인한다 */
class CreateExpenseRequestDtoTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	/** JSON을 읽어 검증 위반이 없으면 true */
	private boolean isValid(String json) {
		return validator.validate(jsonMapper.readValue(json, CreateExpenseRequestDto.class)).isEmpty();
	}

	/** 금액·날짜와 멤버별 부담액 목록이 있으면 통과한다 */
	@Test
	void validExpenseTest() {
		assertThat(isValid("{\"amount\":3000,\"date\":\"2026-12-14\","
			+ "\"split_with_user_id\":[{\"member_id\":2,\"amount\":1500},{\"member_id\":3,\"amount\":1500}]}")).isTrue();
	}

	/** 금액·날짜 누락, 0원, 소수, 분배 목록 누락·비어 있음, 목록 안의 null·id 누락·금액 누락은 거절한다 */
	@Test
	void invalidExpenseTest() {
		String split = "\"split_with_user_id\":[{\"member_id\":2,\"amount\":3000}]";
		assertThat(isValid("{\"date\":\"2026-12-14\"," + split + "}")).isFalse();
		assertThat(isValid("{\"amount\":3000," + split + "}")).isFalse();
		assertThat(isValid("{\"amount\":0,\"date\":\"2026-12-14\"," + split + "}")).isFalse();
		assertThat(isValid("{\"amount\":1.5,\"date\":\"2026-12-14\"," + split + "}")).isFalse();
		assertThat(isValid("{\"amount\":3000,\"date\":\"2026-12-14\"}")).isFalse();
		assertThat(isValid("{\"amount\":3000,\"date\":\"2026-12-14\",\"split_with_user_id\":[]}")).isFalse();
		assertThat(isValid("{\"amount\":3000,\"date\":\"2026-12-14\",\"split_with_user_id\":[null]}")).isFalse();
		assertThat(isValid("{\"amount\":3000,\"date\":\"2026-12-14\","
			+ "\"split_with_user_id\":[{\"amount\":3000}]}")).isFalse();
		assertThat(isValid("{\"amount\":3000,\"date\":\"2026-12-14\","
			+ "\"split_with_user_id\":[{\"member_id\":2}]}")).isFalse();
	}
}
