package com.traveltogether.expense.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.traveltogether.course.service.CoursePlaceService;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;
import com.traveltogether.expense.dto.request.UpdateExpenseRequestDto;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.repository.ExpenseRepository;
import com.traveltogether.expense.repository.SettlementRepository;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.Trip;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;

/** 예산 입력 테스트. TripMemberService는 mock으로 대체한다 */
class ExpenseServiceImplTest {

	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final ExpenseRepository expenseRepository = mock(ExpenseRepository.class);
	private final SettlementRepository settlementRepository = mock(SettlementRepository.class);
	private final CoursePlaceService coursePlaceService = mock(CoursePlaceService.class);
	private final ExpenseService expenseService = new ExpenseServiceImpl(tripMemberService, expenseRepository,
		settlementRepository, coursePlaceService);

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

	/** id만 있는 회원 mock */
	private Member member(long id) {
		Member member = mock(Member.class);
		when(member.getId()).thenReturn(id);
		return member;
	}

	/** 회원 id들로 여행의 현재 멤버 목록을 만들고, 1번 회원을 결제자로 연결한다 */
	private void givenActiveMembers(long... memberIds) {
		Trip trip = mock(Trip.class);
		List<TripMember> members = new java.util.ArrayList<>();
		for (long id : memberIds) {
			members.add(TripMember.createGuest(trip, member(id)));
		}
		when(tripMemberService.getActiveTripMember(1L, memberIds[0])).thenReturn(members.get(0));
		when(tripMemberService.getActiveTripMembers(1L)).thenReturn(members);
		when(expenseRepository.save(any())).thenAnswer(i -> i.getArgument(0));
	}

	private CreateExpenseRequestDto request(int amount, SplitRequestDto... splits) {
		return new CreateExpenseRequestDto("라면", BigDecimal.valueOf(amount), LocalDate.of(2026, 12, 14), null,
			splits.length == 0 ? null : List.of(splits));
	}

	@SuppressWarnings("unchecked")
	private List<Settlement> savedSettlements() {
		ArgumentCaptor<List<Settlement>> captor = ArgumentCaptor.forClass(List.class);
		verify(settlementRepository).saveAll(captor.capture());
		return captor.getValue();
	}

	/** 분담자를 생략하면 전체 멤버로 1/N 분배하고, 결제자 몫은 정산에서 빠진다. 나머지 1원은 앞 순번이 낸다 */
	@Test
	void createExpenseAutoSplitTest() {
		givenActiveMembers(1L, 2L, 3L);

		expenseService.createExpense(1L, 1L, request(1000));

		List<Settlement> settlements = savedSettlements();
		assertThat(settlements).hasSize(2);
		// 1000원 / 3명 = 334, 333, 333. 결제자(1번, 334원)는 빠지므로 2·3번만 333원
		assertThat(settlements).extracting(Settlement::getAmount).containsExactly(333, 333);
	}

	/** 금액을 직접 지정하면 그대로 저장하고 합계가 맞아야 한다 */
	@Test
	void createExpenseGivenSplitTest() {
		givenActiveMembers(1L, 2L, 3L);

		expenseService.createExpense(1L, 1L, request(3000,
			new SplitRequestDto(1L, BigDecimal.valueOf(1000)),
			new SplitRequestDto(2L, BigDecimal.valueOf(2000))));

		List<Settlement> settlements = savedSettlements();
		assertThat(settlements).hasSize(1);
		assertThat(settlements.get(0).getAmount()).isEqualTo(2000);
	}

	/** 일부 인원만 골라 금액 없이 보내면 그 인원끼리 균등 분배한다 */
	@Test
	void createExpensePartialSplitTest() {
		givenActiveMembers(1L, 2L, 3L);

		expenseService.createExpense(1L, 1L, request(3000,
			new SplitRequestDto(1L, null), new SplitRequestDto(3L, null)));

		List<Settlement> settlements = savedSettlements();
		assertThat(settlements).hasSize(1);
		assertThat(settlements.get(0).getAmount()).isEqualTo(1500);
	}

	/** 금액 합계가 다르거나 일부만 금액이 있으면 거절하고 아무것도 저장하지 않는다 */
	@Test
	void createExpenseInvalidAmountTest() {
		givenActiveMembers(1L, 2L);

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(3000,
			new SplitRequestDto(1L, BigDecimal.valueOf(1000)), new SplitRequestDto(2L, BigDecimal.valueOf(1000)))))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SPLIT_AMOUNT));
		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(3000,
			new SplitRequestDto(1L, BigDecimal.valueOf(3000)), new SplitRequestDto(2L, null))))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SPLIT_AMOUNT));
		verify(expenseRepository, never()).save(any());
	}

	/** 여행 멤버가 아닌 사람이나 중복된 사람을 분담자로 넣으면 거절한다 */
	@Test
	void createExpenseInvalidMemberTest() {
		givenActiveMembers(1L, 2L);

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(3000,
			new SplitRequestDto(9L, null))))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SPLIT_MEMBER));
		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(3000,
			new SplitRequestDto(2L, null), new SplitRequestDto(2L, null))))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SPLIT_MEMBER));
	}

	/** 여행 멤버가 아니면 등록할 수 없다 */
	@Test
	void createExpenseNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 3L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> expenseService.createExpense(3L, 1L, request(3000)))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(expenseRepository, never()).save(any());
	}

	/** 분담 금액이 큰 값이라 int로 더하면 넘쳐서 합계가 맞아 보여도 거절한다 */
	@Test
	void createExpenseSumOverflowTest() {
		givenActiveMembers(1L, 2L, 3L);

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(1,
			new SplitRequestDto(1L, BigDecimal.valueOf(2147483647)),
			new SplitRequestDto(2L, BigDecimal.valueOf(2147483647)),
			new SplitRequestDto(3L, BigDecimal.valueOf(3)))))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SPLIT_AMOUNT));
	}

	/** 코스 장소를 연결하면 이 여행의 장소인지 확인하고, 연결하지 않으면 확인하지 않는다 */
	@Test
	void createExpenseCoursePlaceTest() {
		givenActiveMembers(1L, 2L);

		expenseService.createExpense(1L, 1L, new CreateExpenseRequestDto("라면", BigDecimal.valueOf(3000),
			LocalDate.of(2026, 12, 14), 5L, null));
		verify(coursePlaceService).getCoursePlace(1L, 5L);

		expenseService.createExpense(1L, 1L, request(3000));
		verify(coursePlaceService, org.mockito.Mockito.times(1)).getCoursePlace(any(), any());
	}

	/** 없거나 다른 여행의 코스 장소면 거절하고 지출과 정산을 저장하지 않는다 */
	@Test
	void createExpenseInvalidCoursePlaceTest() {
		givenActiveMembers(1L, 2L);
		when(coursePlaceService.getCoursePlace(1L, 9L))
			.thenThrow(new CustomException(ErrorCode.COURSE_PLACE_NOT_FOUND));

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, new CreateExpenseRequestDto("라면",
			BigDecimal.valueOf(3000), LocalDate.of(2026, 12, 14), 9L, null)))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.COURSE_PLACE_NOT_FOUND));
		verify(expenseRepository, never()).save(any());
		verify(settlementRepository, never()).saveAll(any());
	}

	/** 특정 여행·결제자·시작일의 지출 객체 생성 */
	private Expense givenExpense(long tripId, long payerId, LocalDate startDate) {
		Trip trip = mock(Trip.class);
		when(trip.getStartDate()).thenReturn(startDate);
		Member payer = member(payerId);
		Expense expense = Expense.builder()
			.trip(trip)
			.member(payer)
			.title("라면")
			.amount(1000)
			.date(LocalDate.now())
			.build();
		when(expenseRepository.findByIdAndTripIdForUpdate(10L, tripId)).thenReturn(Optional.of(expense));
		return expense;
	}

	/** 여행이 시작된 이후에도 지출 수정은 가능하고 기존 정산을 삭제한 뒤 재분배한다 */
	@Test
	void updateExpenseAfterTripStartTest() {
		givenActiveMembers(1L, 2L);
		Expense expense = givenExpense(1L, 1L, LocalDate.now());
		UpdateExpenseRequestDto updateDto = new UpdateExpenseRequestDto("김밥", BigDecimal.valueOf(4000),
			LocalDate.now(), null, null);

		expenseService.updateExpense(1L, 1L, 10L, updateDto);

		assertThat(expense.getTitle()).isEqualTo("김밥");
		assertThat(expense.getAmount()).isEqualTo(4000);
		verify(settlementRepository).deleteByExpenseId(10L);
		List<Settlement> settlements = savedSettlements();
		assertThat(settlements).hasSize(1);
		assertThat(settlements.get(0).getAmount()).isEqualTo(2000);
	}

	/** 결제자가 아니면 지출을 수정할 수 없다 */
	@Test
	void updateExpenseNotPayerTest() {
		givenActiveMembers(2L, 1L);
		givenExpense(1L, 1L, LocalDate.now());
		UpdateExpenseRequestDto updateDto = new UpdateExpenseRequestDto("김밥", BigDecimal.valueOf(4000),
			LocalDate.now(), null, null);

		assertThatThrownBy(() -> expenseService.updateExpense(2L, 1L, 10L, updateDto))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(settlementRepository, never()).deleteByExpenseId(any());
	}

	/** 여행이 시작된 이후(오늘이 시작일 이상)에는 지출을 삭제할 수 없다 */
	@Test
	void deleteExpenseAfterTripStartTest() {
		givenActiveMembers(1L, 2L);
		givenExpense(1L, 1L, LocalDate.now());

		assertThatThrownBy(() -> expenseService.deleteExpense(1L, 1L, 10L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CANNOT_DELETE_EXPENSE));
		verify(settlementRepository, never()).deleteByExpenseId(any());
		verify(expenseRepository, never()).delete(any());
	}

	/** 여행 시작 전에는 결제자 본인이 지출과 정산 내역을 삭제할 수 있다 */
	@Test
	void deleteExpenseBeforeTripStartTest() {
		givenActiveMembers(1L, 2L);
		Expense expense = givenExpense(1L, 1L, LocalDate.now().plusDays(1));

		expenseService.deleteExpense(1L, 1L, 10L);

		verify(settlementRepository).deleteByExpenseId(10L);
		verify(expenseRepository).delete(expense);
	}

	/** 해당 여행에 지출이 없으면 EXPENSE_NOT_FOUND 예외가 난다 */
	@Test
	void deleteExpenseNotFoundTest() {
		givenActiveMembers(1L, 2L);
		when(expenseRepository.findByIdAndTripIdForUpdate(99L, 1L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> expenseService.deleteExpense(1L, 1L, 99L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXPENSE_NOT_FOUND));
	}
}
