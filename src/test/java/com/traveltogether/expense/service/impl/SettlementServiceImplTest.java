package com.traveltogether.expense.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.traveltogether.expense.dto.response.GetSettlementResponseDto;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.repository.SettlementRepository;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.service.TripMemberService;

/** 정산 목록 조회 테스트. 나는 회원 1이고, TripMemberService와 Repository는 mock으로 대체한다 */
class SettlementServiceImplTest {

	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final SettlementRepository settlementRepository = mock(SettlementRepository.class);
	private final SettlementService settlementService = new SettlementServiceImpl(tripMemberService,
		settlementRepository);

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

	private Settlement settlement(Member payer, Member sender, int amount) {
		Expense expense = Expense.builder().member(payer).amount(amount).date(LocalDate.of(2026, 12, 1)).build();
		return Settlement.builder().expense(expense).member(sender).amount(amount).build();
	}

	private Member member(Long id) {
		Member member = Member.builder().nickname("회원" + id).build();
		ReflectionTestUtils.setField(member, "id", id);
		return member;
	}
}
