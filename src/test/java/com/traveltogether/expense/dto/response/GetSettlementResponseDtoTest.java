package com.traveltogether.expense.dto.response;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.traveltogether.expense.dto.response.GetSettlementResponseDto.SettlementItemResponseDto;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.enums.SettlementDirection;
import com.traveltogether.member.entity.Member;

/** 정산 목록 항목의 계산 테스트. 나는 회원 1, 상대는 회원 2다 */
class GetSettlementResponseDtoTest {

	private final Member me = member(1L, "나");
	private final Member other = member(2L, "상대");

	/** 미완료 행을 상계해 보낼 돈이 남으면 절댓값과 상대의 이름·은행코드·계좌번호를 내려준다 */
	@Test
	void sendNetAmountTest() {
		GetSettlementResponseDto result = GetSettlementResponseDto.of(1L, other,
			List.of(receive(5000), send(12000)));

		assertThat(result.memberId()).isEqualTo(2L);
		assertThat(result.nickname()).isEqualTo("상대");
		assertThat(result.direction()).isEqualTo(SettlementDirection.SEND);
		assertThat(result.amount()).isEqualTo(7000L);
		assertThat(result.completed()).isFalse();
		assertThat(result.memberName()).isEqualTo("김상대");
		assertThat(result.bankCode()).isEqualTo("090");
		assertThat(result.accountNum()).isEqualTo("123-456");
		assertThat(result.items())
			.extracting(SettlementItemResponseDto::settlementId, SettlementItemResponseDto::expenseId,
				SettlementItemResponseDto::title, SettlementItemResponseDto::date, SettlementItemResponseDto::amount,
				SettlementItemResponseDto::direction, SettlementItemResponseDto::endedAt)
			.containsExactly(
				tuple(5000L, 5000L, "지출", LocalDate.of(2026, 12, 1), 5000, SettlementDirection.RECEIVE, null),
				tuple(12000L, 12000L, "지출", LocalDate.of(2026, 12, 1), 12000, SettlementDirection.SEND, null));
	}

	/** 미완료 행이 있으면 완료 행은 합산에서 빼되 items에는 남긴다. 받을 돈이어도 보내지 않은 항목이 있으면 계좌를 내려준다 */
	@Test
	void receiveIncompleteOnlyTest() {
		GetSettlementResponseDto result = GetSettlementResponseDto.of(1L, other,
			List.of(settled(send(50000)), receive(3000), send(1000)));

		assertThat(result.direction()).isEqualTo(SettlementDirection.RECEIVE);
		assertThat(result.amount()).isEqualTo(2000L);
		assertThat(result.completed()).isFalse();
		assertThat(result.memberName()).isEqualTo("김상대");
		assertThat(result.bankCode()).isEqualTo("090");
		assertThat(result.accountNum()).isEqualTo("123-456");
		assertThat(result.items()).hasSize(3);
	}

	/** 미완료 내역이 받기뿐이면, 완료한 보내기가 있어도 계좌는 내려주지 않는다 */
	@Test
	void receiveOnlyIncompleteTest() {
		GetSettlementResponseDto result = GetSettlementResponseDto.of(1L, other,
			List.of(settled(send(8000)), receive(3000)));

		assertThat(result.direction()).isEqualTo(SettlementDirection.RECEIVE);
		assertThat(result.completed()).isFalse();
		assertThat(result.memberName()).isNull();
		assertThat(result.bankCode()).isNull();
		assertThat(result.accountNum()).isNull();
	}

	/** 모두 완료면 전체 행을 합산하고, 보낼 돈이었어도 계좌는 내려주지 않는다 */
	@Test
	void completedTotalTest() {
		GetSettlementResponseDto result = GetSettlementResponseDto.of(1L, other,
			List.of(settled(send(8000)), settled(receive(3000))));

		assertThat(result.direction()).isEqualTo(SettlementDirection.SEND);
		assertThat(result.amount()).isEqualTo(5000L);
		assertThat(result.completed()).isTrue();
		assertThat(result.memberName()).isNull();
		assertThat(result.bankCode()).isNull();
		assertThat(result.accountNum()).isNull();
	}

	/** 미완료 행끼리 상쇄되면 0원이지만 완료는 아니다. 보내지 않은 항목이 있으므로 계좌는 내려준다 */
	@Test
	void zeroNetAmountTest() {
		GetSettlementResponseDto result = GetSettlementResponseDto.of(1L, other,
			List.of(receive(4000), send(4000)));

		assertThat(result.direction()).isEqualTo(SettlementDirection.NONE);
		assertThat(result.amount()).isZero();
		assertThat(result.completed()).isFalse();
		assertThat(result.memberName()).isEqualTo("김상대");
		assertThat(result.bankCode()).isEqualTo("090");
		assertThat(result.accountNum()).isEqualTo("123-456");
	}

	/** 합계가 int 범위를 넘어도 그대로 내려준다 */
	@Test
	void largeAmountTest() {
		GetSettlementResponseDto result = GetSettlementResponseDto.of(1L, other,
			List.of(receive(2_000_000_000), receive(2_000_000_000)));

		assertThat(result.amount()).isEqualTo(4_000_000_000L);
	}

	/** 내가 결제해 상대에게 받을 행 */
	private Settlement receive(int amount) {
		return settlement(me, other, amount);
	}

	/** 상대가 결제해 내가 보낼 행 */
	private Settlement send(int amount) {
		return settlement(other, me, amount);
	}

	private Settlement settled(Settlement settlement) {
		settlement.settle(LocalDateTime.now());
		return settlement;
	}

	/** 지출·정산 id는 구분하기 쉽게 금액과 같은 값을 쓴다 */
	private Settlement settlement(Member payer, Member sender, int amount) {
		Expense expense = Expense.builder()
			.member(payer)
			.title("지출")
			.amount(amount)
			.date(LocalDate.of(2026, 12, 1))
			.build();
		Settlement settlement = Settlement.builder().expense(expense).member(sender).amount(amount).build();
		ReflectionTestUtils.setField(expense, "id", (long)amount);
		ReflectionTestUtils.setField(settlement, "id", (long)amount);
		return settlement;
	}

	private static Member member(Long id, String nickname) {
		Member member = Member.builder().nickname(nickname).build();
		ReflectionTestUtils.setField(member, "id", id);
		ReflectionTestUtils.setField(member, "memberName", "김" + nickname);
		ReflectionTestUtils.setField(member, "bankCode", "090");
		ReflectionTestUtils.setField(member, "accountNum", "123-456");
		return member;
	}
}
