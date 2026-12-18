package com.traveltogether.expense.dto.request;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * 예산 입력·수정 요청. 값이 없거나, 음수이거나, 정수가 아니거나, int 범위를 넘으면 검증에서 400으로 거절된다.
 * Integer로 받으면 0.5 같은 소수가 조용히 잘려 들어가므로 BigDecimal로 받아 소수를 직접 검증한다
 */
public record UpdateBudgetRequestDto(
	@NotNull(message = "예산을 입력해 주세요.")
	@DecimalMin(value = "0", message = "예산은 0 이상이어야 합니다.")
	@DecimalMax(value = "2147483647", message = "예산이 너무 큽니다.")
	@Digits(integer = 10, fraction = 0, message = "예산은 정수로 입력해 주세요.")
	@JsonProperty("budget") BigDecimal budget) {

}
