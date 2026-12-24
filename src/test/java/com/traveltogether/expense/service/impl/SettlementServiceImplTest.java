package com.traveltogether.expense.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.traveltogether.expense.dto.response.GetSettlementResponseDto;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.event.SettlementCompletedEvent;
import com.traveltogether.expense.repository.ExpenseRepository;
import com.traveltogether.expense.repository.SettlementRepository;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;

/** 정산 목록 조회, 완료·되돌리기 테스트. 나는 회원 1이고, TripMemberService와 Repository는 mock으로 대체한다 */
class SettlementServiceImplTest {

	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final SettlementRepository settlementRepository = mock(SettlementRepository.class);
	private final ExpenseRepository expenseRepository = mock(ExpenseRepository.class);
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final SettlementService settlementService = new SettlementServiceImpl(tripMemberService,
		settlementRepository, expenseRepository, eventPublisher);
	/** 잠금 조회가 돌려주는 지출. 기본은 만든 지출 전부다 */
	private final List<Expense> lockedExpenses = new ArrayList<>();
	private long lastExpenseId;

	@BeforeEach
	void stubLock() {
		when(expenseRepository.findAllByTripIdAndMemberIdInForUpdate(10L, List.of(1L, 2L))).thenReturn(lockedExpenses);
		when(tripMemberService.getActiveTripMember(10L, 1L)).thenReturn(TripMember.createGuest(null, member(1L)));
		activeMembers(1L, 2L);
	}

	/** 받을 행과 보낼 행을 상대별로 묶고, 정산 행에 처음 나온 순서로 돌려준다. 멤버 목록은 보지 않는다 */
	@Test
	void getSettlementsTest() {
		Member me = member(1L);
		Member second = member(2L);
		Member third = member(3L);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(
			settlement(third, me, 3000),
			settlement(me, second, 5000),
			settlement(me, third, 1000)));

		List<GetSettlementResponseDto> result = settlementService.getSettlements(1L, 10L);

		assertThat(result)
			.extracting(GetSettlementResponseDto::memberId, GetSettlementResponseDto::amount,
				dto -> dto.items().size())
			.containsExactly(tuple(3L, 2000L, 2), tuple(2L, 5000L, 1));
	}

	/** 정산이 없으면 빈 리스트다 */
	@Test
	void getEmptySettlementsTest() {
		assertThat(settlementService.getSettlements(1L, 10L)).isEmpty();
	}

	/** 여행의 현재 멤버가 아니면 정산을 조회하지 않고 거부한다 */
	@Test
	void getSettlementsForbiddenTest() {
		when(tripMemberService.getActiveTripMember(10L, 1L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> settlementService.getSettlements(1L, 10L)).isInstanceOf(CustomException.class);
		verifyNoInteractions(settlementRepository);
	}

	/** 완료하면 내가 받을 미완료 행만 완료되고 보낼 행은 남는다. 지출 잠금이 정산 조회보다 먼저다 */
	@Test
	void completeSettlementTest() {
		Member me = member(1L);
		Member second = member(2L);
		Settlement receive = settlement(me, second, 5000);
		Settlement send = settlement(second, me, 3000);
		Settlement other = settlement(me, member(3L), 1000);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive, send, other));

		settlementService.updateSettlement(1L, 10L, 2L, true);

		assertThat(receive.getEndedAt()).isNotNull();
		assertThat(send.getEndedAt()).isNull();
		assertThat(other.getEndedAt()).isNull();
		InOrder order = inOrder(expenseRepository, settlementRepository);
		order.verify(expenseRepository).findAllByTripIdAndMemberIdInForUpdate(10L, List.of(1L, 2L));
		order.verify(settlementRepository).findAllByTripIdAndMemberId(10L, 1L);
		// 알림 금액은 순액(2,000)이 아니라 받았다고 확인한 금액이다
		verify(eventPublisher).publishEvent(new SettlementCompletedEvent(10L, 1L, "회원1", 2L, 5000));
	}

	/** 보낼 쪽은 완료할 수도 되돌릴 수도 없다 */
	@Test
	void updateSettlementSenderForbiddenTest() {
		Settlement send = settlement(member(2L), member(1L), 3000);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(send));

		assertErrorCode(true, ErrorCode.FORBIDDEN);
		assertThat(send.getEndedAt()).isNull();

		send.settle(LocalDateTime.now());
		assertErrorCode(false, ErrorCode.FORBIDDEN);
		assertThat(send.getEndedAt()).isNotNull();
	}

	/** 받을 행이 이미 완료됐으면 남은 보낼 행을 건드리지 않고, 알림 없이 성공한다 */
	@Test
	void completeSettlementAlreadyReceivedTest() {
		Settlement receive = settlement(member(1L), member(2L), 5000);
		receive.settle(LocalDateTime.now());
		Settlement send = settlement(member(2L), member(1L), 3000);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive, send));

		settlementService.updateSettlement(1L, 10L, 2L, true);

		assertThat(send.getEndedAt()).isNull();
		verifyNoInteractions(eventPublisher);
	}

	/** 되돌리기는 내가 받을 행만 풀고, 상대가 확인한 보낼 행은 그대로 둔다 */
	@Test
	void cancelSettlementReceivedOnlyTest() {
		Settlement receive = settlement(member(1L), member(2L), 5000);
		Settlement send = settlement(member(2L), member(1L), 3000);
		receive.settle(LocalDateTime.of(2026, 12, 2, 10, 0));
		send.settle(LocalDateTime.of(2026, 12, 3, 10, 0));
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive, send));

		settlementService.updateSettlement(1L, 10L, 2L, false);

		assertThat(receive.getEndedAt()).isNull();
		assertThat(send.getEndedAt()).isNotNull();
	}

	/** 예전 상계로 같은 시각에 닫힌 양방향 행은, 순액을 받은 사람이 되돌리면 함께 풀린다 */
	@Test
	void cancelNettedSettlementTest() {
		Settlement receive = settlement(member(1L), member(2L), 3000);
		Settlement send = settlement(member(2L), member(1L), 1000);
		LocalDateTime endedAt = LocalDateTime.of(2026, 12, 2, 10, 0);
		receive.settle(endedAt);
		send.settle(endedAt);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive, send));

		settlementService.updateSettlement(1L, 10L, 2L, false);

		assertThat(receive.getEndedAt()).isNull();
		assertThat(send.getEndedAt()).isNull();
	}

	/** 상계에서 순액을 보낸 사람은 받을 행이 있어도 되돌릴 수 없다 */
	@Test
	void cancelNettedSettlementSenderForbiddenTest() {
		Settlement receive = settlement(member(1L), member(2L), 1000);
		Settlement send = settlement(member(2L), member(1L), 3000);
		LocalDateTime endedAt = LocalDateTime.of(2026, 12, 2, 10, 0);
		receive.settle(endedAt);
		send.settle(endedAt);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive, send));

		assertErrorCode(false, ErrorCode.FORBIDDEN);
		assertThat(receive.getEndedAt()).isNotNull();
		assertThat(send.getEndedAt()).isNotNull();
	}

	/** 내가 차액을 보낸 상계 묶음은 두고, 따로 완료한 받을 행만 되돌린다 */
	@Test
	void cancelSettlementByEndedAtTest() {
		Settlement receive = settlement(member(1L), member(2L), 1000);
		Settlement send = settlement(member(2L), member(1L), 3000);
		Settlement later = settlement(member(1L), member(2L), 5000);
		LocalDateTime endedAt = LocalDateTime.of(2026, 12, 2, 10, 0);
		receive.settle(endedAt);
		send.settle(endedAt);
		later.settle(endedAt.plusDays(1));
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive, send, later));

		settlementService.updateSettlement(1L, 10L, 2L, false);

		assertThat(receive.getEndedAt()).isNotNull();
		assertThat(send.getEndedAt()).isNotNull();
		assertThat(later.getEndedAt()).isNull();
	}

	/** 상대가 나갔으면 보낼 행만 있어도 남은 사람이 닫을 수 있고, 알림은 보내지 않는다 */
	@Test
	void completeSettlementLeftTargetSendTest() {
		activeMembers(1L);
		Settlement send = settlement(member(2L), member(1L), 3000);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(send));

		settlementService.updateSettlement(1L, 10L, 2L, true);

		assertThat(send.getEndedAt()).isNotNull();
		verifyNoInteractions(eventPublisher);
	}

	/** 되돌리면 완료일이 비고, 이미 요청한 상태면 그대로 성공한다 */
	@Test
	void cancelSettlementTest() {
		Settlement receive = settlement(member(1L), member(2L), 5000);
		receive.settle(LocalDateTime.now());
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive));

		settlementService.updateSettlement(1L, 10L, 2L, false);
		assertThat(receive.getEndedAt()).isNull();

		settlementService.updateSettlement(1L, 10L, 2L, false);
		assertThat(receive.getEndedAt()).isNull();
	}

	/** 지출 잠금을 기다리는 사이 내가 여행에서 나갔으면 완료하지 않는다 */
	@Test
	void completeSettlementRequesterLeftTest() {
		Settlement receive = settlement(member(1L), member(2L), 5000);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive));
		when(tripMemberService.getActiveTripMember(10L, 1L)).thenReturn(TripMember.createGuest(null, member(1L)))
			.thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertErrorCode(true, ErrorCode.FORBIDDEN);
		assertThat(receive.getEndedAt()).isNull();
		verifyNoInteractions(eventPublisher);
	}

	/** 상대와의 정산이 없으면 SETTLEMENT_NOT_FOUND다 */
	@Test
	void updateSettlementNotFoundTest() {
		assertErrorCode(true, ErrorCode.SETTLEMENT_NOT_FOUND);
	}

	/** 여행 멤버가 아닌 사람과 정산도 없으면, 되돌리기도 완료와 똑같이 SETTLEMENT_NOT_FOUND다 */
	@Test
	void cancelSettlementNotFoundTest() {
		when(tripMemberService.getActiveTripMember(10L, 2L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertErrorCode(false, ErrorCode.SETTLEMENT_NOT_FOUND);
	}

	/** 자기 자신을 대상으로 하면 지출 행을 잠그지 않고 SETTLEMENT_NOT_FOUND다 */
	@Test
	void updateSettlementSelfTest() {
		assertThatThrownBy(() -> settlementService.updateSettlement(1L, 10L, 1L, true))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTLEMENT_NOT_FOUND));
		verifyNoInteractions(expenseRepository);
	}

	/** 나간 상대와는 완료는 되지만 되돌릴 수 없다 */
	@Test
	void updateSettlementLeftTargetTest() {
		activeMembers(1L);
		Settlement receive = settlement(member(1L), member(2L), 5000);
		Settlement send = settlement(member(2L), member(1L), 3000);
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(receive, send));
		when(tripMemberService.getActiveTripMember(10L, 2L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		settlementService.updateSettlement(1L, 10L, 2L, true);

		assertErrorCode(false, ErrorCode.FORBIDDEN);
		assertThat(receive.getEndedAt()).isNotNull();
		assertThat(send.getEndedAt()).isNotNull();
	}

	/** 회원 1이 여행 10에서 회원 2와의 정산을 바꾸려 할 때 나는 에러 코드를 확인한다 */
	private void assertErrorCode(boolean completed, ErrorCode errorCode) {
		assertThatThrownBy(() -> settlementService.updateSettlement(1L, 10L, 2L, completed))
			.isInstanceOfSatisfying(CustomException.class, e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
	}

	/** 잠근 뒤에 등록돼 잠기지 않은 지출의 정산은 조회에 잡혀도 완료하지 않는다 */
	@Test
	void completeSettlementLockedExpenseOnlyTest() {
		Settlement locked = settlement(member(1L), member(2L), 5000);
		Settlement addedLater = settlement(member(1L), member(2L), 3000);
		lockedExpenses.remove(addedLater.getExpense());
		when(settlementRepository.findAllByTripIdAndMemberId(10L, 1L)).thenReturn(List.of(locked, addedLater));

		settlementService.updateSettlement(1L, 10L, 2L, true);

		assertThat(locked.getEndedAt()).isNotNull();
		assertThat(addedLater.getEndedAt()).isNull();
	}

	/** 여행의 현재 멤버를 정한다 */
	private void activeMembers(Long... ids) {
		List<TripMember> members = Arrays.stream(ids).map(id -> TripMember.createGuest(null, member(id))).toList();
		when(tripMemberService.getActiveTripMembers(10L)).thenReturn(members);
	}

	private Settlement settlement(Member payer, Member sender, int amount) {
		Expense expense = Expense.builder().member(payer).amount(amount).date(LocalDate.of(2026, 12, 1)).build();
		ReflectionTestUtils.setField(expense, "id", ++lastExpenseId);
		lockedExpenses.add(expense);
		return Settlement.builder().expense(expense).member(sender).amount(amount).build();
	}

	private Member member(Long id) {
		Member member = Member.builder().nickname("회원" + id).build();
		ReflectionTestUtils.setField(member, "id", id);
		return member;
	}
}
