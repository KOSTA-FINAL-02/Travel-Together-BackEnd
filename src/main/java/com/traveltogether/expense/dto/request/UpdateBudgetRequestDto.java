package com.traveltogether.expense.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 예산 입력·수정 요청. 값이 없거나 음수면 검증에서 400으로 거절된다 */
public record UpdateBudgetRequestDto(
	@NotNull(message = "예산을 입력해 주세요.")
	@Min(value = 0, message = "예산은 0 이상이어야 합니다.")
	@JsonProperty("budget") Integer budget) {

}
