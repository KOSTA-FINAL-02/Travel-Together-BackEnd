package com.traveltogether.expense.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotNull;

/** 정산 완료(true) 또는 되돌리기(false) 요청 */
public record UpdateSettlementRequestDto(
	@NotNull(message = "완료 여부를 입력해 주세요.")
	@JsonProperty("completed") Boolean completed) {
}
