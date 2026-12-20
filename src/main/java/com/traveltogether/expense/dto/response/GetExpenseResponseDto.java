package com.traveltogether.expense.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;

/** 지출 내역 목록의 항목 하나: 지출 정보와 인원별 분배(정산) 목록 */
public record GetExpenseResponseDto(
	@JsonProperty("expense_id") Long expenseId,
	@JsonProperty("payer_id") Long payerId,
	@JsonProperty("payer_nickname") String payerNickname,
	@JsonProperty("title") String title,
	@JsonProperty("amount") Integer amount,
	@JsonProperty("date") LocalDate date,
	@JsonProperty("course_place_id") Long coursePlaceId,
	@JsonProperty("splits") List<SplitResponseDto> splits
) {

	/** 인원별 분배 한 건. endedAt이 null이면 미정산이다 */
	public record SplitResponseDto(
		@JsonProperty("member_id") Long memberId,
		@JsonProperty("nickname") String nickname,
		@JsonProperty("amount") Integer amount,
		@JsonProperty("ended_at") LocalDateTime endedAt
	) {

		public static SplitResponseDto from(Settlement settlement) {
			return new SplitResponseDto(settlement.getMember().getId(), settlement.getMember().getNickname(),
				settlement.getAmount(), settlement.getEndedAt());
		}
	}

	public static GetExpenseResponseDto from(Expense expense, List<Settlement> settlements) {
		return new GetExpenseResponseDto(expense.getId(), expense.getMember().getId(),
			expense.getMember().getNickname(), expense.getTitle(), expense.getAmount(), expense.getDate(),
			expense.getCoursePlaceId(), settlements.stream().map(SplitResponseDto::from).toList());
	}
}
