package com.traveltogether.expense.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateBudgetRequestDto(
	@NotNull(message = "예산을 입력해 주세요.")
	@Min(value = 0, message = "예산은 0 이상이어야 합니다.")
	@JsonProperty("budget") Integer budget) {

}
