package com.traveltogether.expense.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import tools.jackson.databind.json.JsonMapper;

/** 예산 요청 검증 테스트. JSON을 읽어 검증까지 거친 결과가 통과인지 거절인지 확인한다 */
class UpdateBudgetRequestDtoTest {

	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	/** JSON을 읽어 검증 위반이 없으면 true */
	private boolean isValid(String json) {
		UpdateBudgetRequestDto dto = jsonMapper.readValue(json, UpdateBudgetRequestDto.class);
		return validator.validate(dto).isEmpty();
	}

	/** 0 이상의 정수는 통과한다 */
	@Test
	void validBudgetTest() {
		assertThat(isValid("{\"budget\":0}")).isTrue();
		assertThat(isValid("{\"budget\":30000}")).isTrue();
		assertThat(isValid("{\"budget\":2147483647}")).isTrue();
	}

	/** 소수·음수·없는 값·int 범위 초과는 거절한다 */
	@Test
	void invalidBudgetTest() {
		assertThat(isValid("{\"budget\":-0.5}")).isFalse();
		assertThat(isValid("{\"budget\":1.7}")).isFalse();
		assertThat(isValid("{\"budget\":-1}")).isFalse();
		assertThat(isValid("{}")).isFalse();
		assertThat(isValid("{\"budget\":2147483648}")).isFalse();
		assertThat(isValid("{\"budget\":99999999999999999999}")).isFalse();
	}
}
