package com.traveltogether.expense.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 지출 등록 요청. 결제자는 요청 본문이 아니라 토큰의 회원이다.
 * 금액은 소수가 조용히 잘리지 않도록 BigDecimal로 받아 검증한다(예산 요청과 같은 방식)
 *
 * @param title 지출명. 코스 장소를 연결해도 프론트가 장소명을 채워 보낸다. 정산 내역과 알림에 이 이름을 쓴다
 * @param date 지출 날짜. 일차에 속하지 않거나(기타) 여행 날짜를 정하기 전이면 null이다
 * @param splitWithUserId 멤버별 부담액 목록. 1/N이든 결제자가 고친 값이든 프론트가 이 목록으로 보내며, 서버는 자동 분배하지 않는다
 */
public record CreateExpenseRequestDto(
	@NotBlank(message = "지출명을 입력해 주세요.")
	@Size(max = 100, message = "지출명은 100자 이하여야 합니다.")
	@JsonProperty("title") String title,

	@NotNull(message = "금액을 입력해 주세요.")
	@DecimalMin(value = "1", message = "금액은 1 이상이어야 합니다.")
	@DecimalMax(value = "2147483647", message = "금액이 너무 큽니다.")
	@Digits(integer = 10, fraction = 0, message = "금액은 정수로 입력해 주세요.")
	@JsonProperty("amount") BigDecimal amount,

	@JsonProperty("date") LocalDate date,

	@JsonProperty("course_place_id") Long coursePlaceId,

	@NotEmpty(message = "분담자 목록을 입력해 주세요.")
	@Valid
	@JsonProperty("split_with_user_id") List<@NotNull(message = "분담자를 입력해 주세요.") SplitRequestDto> splitWithUserId) {

	/**
	 * 분담자 한 명. member_id는 회원 ID(여행 멤버여야 함)이고,
	 * amount는 그 사람의 부담액이고, 전원의 합계가 지출 금액과 같아야 한다
	 */
	public record SplitRequestDto(
		@NotNull(message = "분담자를 입력해 주세요.")
		@JsonProperty("member_id") Long memberId,

		@NotNull(message = "분담 금액을 입력해 주세요.")
		@DecimalMin(value = "0", message = "분담 금액은 0 이상이어야 합니다.")
		@DecimalMax(value = "2147483647", message = "분담 금액이 너무 큽니다.")
		@Digits(integer = 10, fraction = 0, message = "분담 금액은 정수로 입력해 주세요.")
		@JsonProperty("amount") BigDecimal amount) {

	}
}
