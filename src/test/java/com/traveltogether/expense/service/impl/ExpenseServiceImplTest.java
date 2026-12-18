package com.traveltogether.expense.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;

/** 예산 입력 테스트. TripMemberService는 mock으로 대체한다 */
class ExpenseServiceImplTest {

	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final ExpenseService expenseService = new ExpenseServiceImpl(tripMemberService);

	/** 멤버의 예산이 입력한 값으로 바뀐다. 처음 생성된 멤버의 예산은 0이다 */
	@Test
	void updateBudgetTest() {
		TripMember tripMember = TripMember.createGuest(null, null);
		assertThat(tripMember.getBudget()).isZero();
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenReturn(tripMember);

		assertThat(expenseService.updateBudget(2L, 1L, 30000)).isEqualTo(30000);
		assertThat(tripMember.getBudget()).isEqualTo(30000);
	}

	/** 저장된 본인 예산을 돌려준다. 입력한 적 없으면 0이다 */
	@Test
	void getBudgetTest() {
		TripMember tripMember = TripMember.createGuest(null, null);
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenReturn(tripMember);
		assertThat(expenseService.getBudget(2L, 1L)).isZero();

		tripMember.updateBudget(30000);
		assertThat(expenseService.getBudget(2L, 1L)).isEqualTo(30000);
	}

	/** 여행 멤버가 아니면 조회도 FORBIDDEN이다 */
	@Test
	void getBudgetNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 3L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> expenseService.getBudget(3L, 1L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
	}

	/** 여행 멤버가 아니면 FORBIDDEN이고 예산은 바뀌지 않는다 */
	@Test
	void updateBudgetNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 3L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> expenseService.updateBudget(3L, 1L, 100))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
	}
}
