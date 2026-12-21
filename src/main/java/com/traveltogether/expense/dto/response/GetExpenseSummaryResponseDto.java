package com.traveltogether.expense.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 내 지출 요약: 내가 쓴 돈, 나의 총 예산, 예산 대비 사용 비율(%) */
public record GetExpenseSummaryResponseDto(
	@JsonProperty("spent_amount") long spentAmount,
	@JsonProperty("budget") int budget,
	@JsonProperty("usage_rate") long usageRate
) {

	/**
	 * 사용 비율은 반올림한 정수 %다(646000 / 1200000 = 53.83 → 54). 예산이 0 이하면 0으로 나누지 않고 0으로 둔다.
	 * 100%를 넘어도 상한을 걸지 않고 그대로 내려준다. 예산이 매우 작으면 int 범위를 넘을 수 있어 long으로 둔다(초과 표시는 프론트 몫)
	 */
	public static GetExpenseSummaryResponseDto of(long spentAmount, int budget) {
		long usageRate = budget <= 0 ? 0L : Math.round(spentAmount * 100.0 / budget);
		return new GetExpenseSummaryResponseDto(spentAmount, budget, usageRate);
	}
}
