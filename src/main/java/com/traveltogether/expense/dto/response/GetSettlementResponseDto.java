package com.traveltogether.expense.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.enums.SettlementDirection;
import com.traveltogether.member.entity.Member;

/** 정산 목록의 항목 하나: 상대 한 명과 주고받을 순액, 그 근거가 되는 정산 내역 */
public record GetSettlementResponseDto(
	@JsonProperty("member_id") Long memberId,
	@JsonProperty("nickname") String nickname,
	@JsonProperty("direction") SettlementDirection direction,
	@JsonProperty("amount") long amount,
	@JsonProperty("completed") boolean completed,
	@JsonProperty("member_name") String memberName,
	@JsonProperty("bank_code") String bankCode,
	@JsonProperty("account_num") String accountNum,
	@JsonProperty("items") List<SettlementItemResponseDto> items
) {

	/** 정산 내역 한 건. direction은 나 기준이고, endedAt이 null이면 미정산이다 */
	public record SettlementItemResponseDto(
		@JsonProperty("settlement_id") Long settlementId,
		@JsonProperty("expense_id") Long expenseId,
		@JsonProperty("title") String title,
		@JsonProperty("date") LocalDate date,
		@JsonProperty("amount") Integer amount,
		@JsonProperty("direction") SettlementDirection direction,
		@JsonProperty("ended_at") LocalDateTime endedAt
	) {

		/** 결제자가 나면 받을 돈, 아니면 보낼 돈이다 */
		public static SettlementItemResponseDto of(Long memberId, Settlement settlement) {
			SettlementDirection direction = settlement.getExpense().getMember().getId().equals(memberId)
				? SettlementDirection.RECEIVE : SettlementDirection.SEND;
			return new SettlementItemResponseDto(settlement.getId(), settlement.getExpense().getId(),
				settlement.getExpense().getTitle(), settlement.getExpense().getDate(), settlement.getAmount(),
				direction, settlement.getEndedAt());
		}
	}

	/**
	 * settlements에는 나(memberId)와 상대(counterpart) 사이의 정산만 넘긴다.
	 * 순액은 받을 합계 - 보낼 합계다. 미완료 행이 있으면 미완료 행만, 모두 완료면 전체 행을 합산한다.
	 * 상대의 이름·은행코드·계좌번호는 아직 보내지 않은 항목이 있을 때 내려준다
	 */
	public static GetSettlementResponseDto of(Long memberId, Member counterpart, List<Settlement> settlements) {
		List<SettlementItemResponseDto> items = settlements.stream()
			.map(settlement -> SettlementItemResponseDto.of(memberId, settlement))
			.toList();
		boolean completed = items.stream().allMatch(item -> item.endedAt() != null);
		long netAmount = items.stream()
			.filter(item -> completed || item.endedAt() == null)
			.mapToLong(item -> item.direction() == SettlementDirection.RECEIVE
				? item.amount().longValue() : -item.amount().longValue())
			.sum();
		SettlementDirection direction = netAmount > 0 ? SettlementDirection.RECEIVE
			: netAmount < 0 ? SettlementDirection.SEND : SettlementDirection.NONE;
		// 상계 결과가 받을 돈이나 0원이어도, 보내지 않은 항목이 있으면 계좌가 필요하다
		boolean showAccount = items.stream()
			.anyMatch(item -> item.direction() == SettlementDirection.SEND && item.endedAt() == null);

		return new GetSettlementResponseDto(counterpart.getId(), counterpart.getNickname(), direction,
			Math.abs(netAmount), completed, showAccount ? counterpart.getMemberName() : null,
			showAccount ? counterpart.getBankCode() : null,
			showAccount ? counterpart.getAccountNum() : null, items);
	}
}
