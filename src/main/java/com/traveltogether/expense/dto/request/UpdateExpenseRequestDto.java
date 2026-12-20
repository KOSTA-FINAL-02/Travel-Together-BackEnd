package com.traveltogether.expense.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 지출 수정 요청. 결제자는 기존 지출의 결제자를 유지한다.
 * 여행이 시작된 이후에도 지출 수정은 가능하다.
 *
 * @param splitWithUserId 멤버별 부담액 목록. 1/N이든 결제자가 고친 값이든 프론트가 이 목록으로 보내며, 서버는 자동 분배하지 않는다
 */
public record UpdateExpenseRequestDto(
	@Size(max = 100, message = "지출명은 100자 이하여야 합니다.")
	@JsonProperty("title") String title,

	@NotNull(message = "금액을 입력해 주세요.")
	@DecimalMin(value = "1", message = "금액은 1 이상이어야 합니다.")
	@DecimalMax(value = "2147483647", message = "금액이 너무 큽니다.")
	@Digits(integer = 10, fraction = 0, message = "금액은 정수로 입력해 주세요.")
	@JsonProperty("amount") BigDecimal amount,

	@NotNull(message = "날짜를 입력해 주세요.")
	@JsonProperty("date") LocalDate date,

	@JsonProperty("course_place_id") Long coursePlaceId,

	@NotEmpty(message = "분담자 목록을 입력해 주세요.")
	@Valid
	@JsonProperty("split_with_user_id") List<@NotNull(message = "분담자를 입력해 주세요.") SplitRequestDto> splitWithUserId) {
}
