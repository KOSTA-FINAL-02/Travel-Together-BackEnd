package com.traveltogether.expense.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.context.ApplicationEventPublisher;

import com.traveltogether.course.service.CoursePlaceService;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;
import com.traveltogether.expense.dto.response.GetExpenseResponseDto;
import com.traveltogether.expense.dto.response.GetExpenseSummaryResponseDto;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.event.ExpenseCreatedEvent;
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
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final ExpenseService expenseService = new ExpenseServiceImpl(tripMemberService, expenseRepository,
		settlementRepository, coursePlaceService, eventPublisher);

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

	/** 예산과 세 합계(결제·받을 돈·보낼 돈)를 정해 둔 멤버(회원 2, 여행 1)로 요약을 조회한다 */
	private GetExpenseSummaryResponseDto givenSummary(int budget, long paid, long receivable, long payable) {
		TripMember tripMember = TripMember.createGuest(null, null);
		tripMember.updateBudget(budget);
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenReturn(tripMember);
		when(expenseRepository.sumAmountByTripIdAndMemberId(1L, 2L)).thenReturn(paid);
		when(settlementRepository.sumReceivableByTripIdAndMemberId(1L, 2L)).thenReturn(receivable);
		when(settlementRepository.sumPayableByTripIdAndMemberId(1L, 2L)).thenReturn(payable);
		return expenseService.getExpenseSummary(2L, 1L);
	}

	/** 내가 쓴 돈 = 결제 합계 - 받을 돈 + 보낼 돈. 30,000 - 20,000 + 5,000 = 15,000이다 */
	@Test
	void getExpenseSummaryTest() {
		GetExpenseSummaryResponseDto result = givenSummary(100000, 30000L, 20000L, 5000L);

		assertThat(result.spentAmount()).isEqualTo(15000L);
		assertThat(result.budget()).isEqualTo(100000);
	}

	/** 사용 비율은 반올림한다. 646,000 / 1,200,000 = 53.83이라 54%다 */
	@Test
	void getExpenseSummaryRateTest() {
		GetExpenseSummaryResponseDto result = givenSummary(1200000, 646000L, 0L, 0L);

		assertThat(result.spentAmount()).isEqualTo(646000L);
		assertThat(result.usageRate()).isEqualTo(54L);
	}

	/** 예산이 0이면 0으로 나누지 않고 비율은 0이다. 예외도 나지 않는다 */
	@Test
	void getExpenseSummaryZeroBudgetTest() {
		GetExpenseSummaryResponseDto result = givenSummary(0, 5000L, 0L, 0L);

		assertThat(result.spentAmount()).isEqualTo(5000L);
		assertThat(result.usageRate()).isZero();
	}

	/** 예산을 넘겨 써도 100%로 자르지 않고 그대로 내려준다. 5,000 / 4,000 = 125% */
	@Test
	void getExpenseSummaryOverBudgetTest() {
		GetExpenseSummaryResponseDto result = givenSummary(4000, 5000L, 0L, 0L);

		assertThat(result.usageRate()).isEqualTo(125L);
	}

	/** 여행 멤버가 아니면 요약도 FORBIDDEN이고 합계를 조회하지 않는다 */
	@Test
	void getExpenseSummaryNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 3L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> expenseService.getExpenseSummary(3L, 1L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(expenseRepository, never()).sumAmountByTripIdAndMemberId(any(), any());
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
		when(member.getNickname()).thenReturn("닉네임" + id);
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

	/** 회원 id와 부담액으로 분배 항목 하나를 만든다 */
	private SplitRequestDto split(long memberId, int amount) {
		return new SplitRequestDto(memberId, BigDecimal.valueOf(amount));
	}

	@SuppressWarnings("unchecked")
	private List<Settlement> savedSettlements() {
		ArgumentCaptor<List<Settlement>> captor = ArgumentCaptor.forClass(List.class);
		verify(settlementRepository).saveAll(captor.capture());
		return captor.getValue();
	}

	/** 멤버별 부담액을 그대로 저장한다. 결제자 본인 몫은 정산에서 빠지고 서버가 다시 분배하지 않는다 */
	@Test
	void createExpenseGivenSplitTest() {
		givenActiveMembers(1L, 2L, 3L);

		expenseService.createExpense(1L, 1L, request(1000, split(1L, 334), split(2L, 333), split(3L, 333)));

		List<Settlement> settlements = savedSettlements();
		assertThat(settlements).extracting(Settlement::getAmount).containsExactly(333, 333);
	}

	/** 이벤트에는 보낼 돈이 생긴 사람만 담는다. 결제자 본인과 0원은 빠지고, 지출명은 앞뒤 공백을 뗀다 */
	@Test
	void createExpenseEventTest() {
		givenActiveMembers(1L, 2L, 3L);

		expenseService.createExpense(1L, 1L, new CreateExpenseRequestDto("  라면  ", BigDecimal.valueOf(1000),
			LocalDate.of(2026, 12, 14), null, List.of(split(1L, 400), split(2L, 600), split(3L, 0))));

		// 저장이 mock이라 지출 id는 null이다
		verify(eventPublisher).publishEvent(
			new ExpenseCreatedEvent(1L, null, 1L, "닉네임1", "라면", Map.of(2L, 600)));
	}

	/** 결제자 본인만 분담해 정산이 없으면 이벤트를 발행하지 않는다 */
	@Test
	void createExpenseNoSettlementEventTest() {
		givenActiveMembers(1L, 2L);

		expenseService.createExpense(1L, 1L, request(3000, split(1L, 3000)));

		verifyNoInteractions(eventPublisher);
	}

	/** 코스 장소 잠금을 기다리는 사이 결제자가 여행에서 나갔으면 거절하고 저장하지 않는다 */
	@Test
	void createExpensePayerLeftTest() {
		givenActiveMembers(1L, 2L);
		List<TripMember> remaining = List.of(TripMember.createGuest(null, member(2L)));
		when(tripMemberService.getActiveTripMembers(1L)).thenReturn(remaining);

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(3000, split(2L, 3000))))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(expenseRepository, never()).save(any());
		verifyNoInteractions(eventPublisher);
	}

	/** 분배 목록이 비어 있으면 거절한다. 서버가 자동 분배하지 않는다 */
	@Test
	void createExpenseEmptySplitTest() {
		givenActiveMembers(1L, 2L);

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(3000)))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SPLIT_MEMBER));
		verify(expenseRepository, never()).save(any());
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

	/** 합계가 맞아도 음수 분담액이 있으면 거절하고 아무것도 저장하지 않는다 */
	@Test
	void createExpenseNegativeAmountTest() {
		givenActiveMembers(1L, 2L);

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, request(3000, split(1L, 4000), split(2L, -1000))))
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
			LocalDate.of(2026, 12, 14), 5L, List.of(split(1L, 3000))));
		verify(coursePlaceService).getCoursePlace(1L, 5L);

		expenseService.createExpense(1L, 1L, request(3000, split(1L, 3000)));
		verify(coursePlaceService, org.mockito.Mockito.times(1)).getCoursePlace(any(), any());
	}

	/** 없거나 다른 여행의 코스 장소면 거절하고 지출과 정산을 저장하지 않는다 */
	@Test
	void createExpenseInvalidCoursePlaceTest() {
		givenActiveMembers(1L, 2L);
		when(coursePlaceService.getCoursePlace(1L, 9L))
			.thenThrow(new CustomException(ErrorCode.COURSE_PLACE_NOT_FOUND));

		assertThatThrownBy(() -> expenseService.createExpense(1L, 1L, new CreateExpenseRequestDto("라면",
			BigDecimal.valueOf(3000), LocalDate.of(2026, 12, 14), 9L, List.of(split(1L, 3000)))))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.COURSE_PLACE_NOT_FOUND));
		verify(expenseRepository, never()).save(any());
		verify(settlementRepository, never()).saveAll(any());
	}

	/** 특정 여행·결제자의 지출 객체 생성 */
	private Expense givenExpense(long tripId, long payerId) {
		Trip trip = mock(Trip.class);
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

	/** 결제자 본인은 여행 시작 여부와 상관없이 지출과 정산 내역을 삭제할 수 있다 */
	@Test
	void deleteExpenseTest() {
		givenActiveMembers(1L, 2L);
		Expense expense = givenExpense(1L, 1L);

		expenseService.deleteExpense(1L, 1L, 10L);

		verify(settlementRepository).deleteByExpenseId(10L);
		verify(expenseRepository).delete(expense);
	}

	/** 지출 잠금을 기다리는 사이 여행에서 나갔으면 삭제하지 않는다 */
	@Test
	void deleteExpensePayerLeftTest() {
		givenExpense(1L, 1L);
		when(tripMemberService.getActiveTripMember(1L, 1L)).thenReturn(TripMember.createGuest(null, null))
			.thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> expenseService.deleteExpense(1L, 1L, 10L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(settlementRepository, never()).deleteByExpenseId(any());
		verify(expenseRepository, never()).delete(any());
	}

	/** 결제자가 아니면 지출을 삭제할 수 없다 */
	@Test
	void deleteExpenseNotPayerTest() {
		givenActiveMembers(2L, 1L);
		givenExpense(1L, 1L);

		assertThatThrownBy(() -> expenseService.deleteExpense(2L, 1L, 10L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(settlementRepository, never()).deleteByExpenseId(any());
		verify(expenseRepository, never()).delete(any());
	}

	/** 완료 처리된 정산이 있으면 결제자라도 삭제할 수 없고 정산도 남는다 */
	@Test
	void deleteExpenseSettledTest() {
		givenActiveMembers(1L, 2L);
		givenExpense(1L, 1L);
		when(settlementRepository.existsByExpenseIdAndEndedAtIsNotNull(10L)).thenReturn(true);

		assertThatThrownBy(() -> expenseService.deleteExpense(1L, 1L, 10L))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTLED_EXPENSE));
		verify(settlementRepository, never()).deleteByExpenseId(any());
		verify(expenseRepository, never()).delete(any());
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

	/** id·결제자·제목만 있는 지출 mock */
	private Expense listedExpense(long expenseId, long payerId, String title) {
		Expense expense = mock(Expense.class);
		when(expense.getId()).thenReturn(expenseId);
		Member payer = member(payerId);
		when(expense.getMember()).thenReturn(payer);
		when(expense.getTitle()).thenReturn(title);
		when(expense.getAmount()).thenReturn(1000);
		when(expense.getDate()).thenReturn(LocalDate.of(2026, 12, 14));
		return expense;
	}

	/** 지출에 연결된 정산(분담자, 금액) mock */
	private Settlement listedSettlement(Expense expense, long memberId, int amount) {
		Settlement settlement = mock(Settlement.class);
		when(settlement.getExpense()).thenReturn(expense);
		Member splitMember = member(memberId);
		when(settlement.getMember()).thenReturn(splitMember);
		when(settlement.getAmount()).thenReturn(amount);
		return settlement;
	}

	/** 날짜 없이 호출하면 여행 전체 지출을 가져오고, 멤버별 정산이 지출별로 묶여 DTO로 나온다 */
	@Test
	void getExpensesTest() {
		Expense first = listedExpense(10L, 1L, "라면");
		Expense second = listedExpense(11L, 2L, "택시");
		when(expenseRepository.findAllByTripId(1L)).thenReturn(List.of(first, second));
		List<Settlement> settlements = List.of(
			listedSettlement(first, 2L, 500), listedSettlement(first, 3L, 500), listedSettlement(second, 1L, 1000));
		when(settlementRepository.findAllByExpenseIdIn(List.of(10L, 11L))).thenReturn(settlements);

		List<GetExpenseResponseDto> result = expenseService.getExpenses(1L, 1L, null);

		assertThat(result).extracting(GetExpenseResponseDto::title).containsExactly("라면", "택시");
		assertThat(result.get(0).payerId()).isEqualTo(1L);
		assertThat(result.get(0).payerNickname()).isEqualTo("닉네임1");
		assertThat(result.get(0).splits()).extracting(GetExpenseResponseDto.SplitResponseDto::nickname)
			.containsExactly("닉네임2", "닉네임3");
		assertThat(result.get(0).splits()).extracting(GetExpenseResponseDto.SplitResponseDto::memberId,
			GetExpenseResponseDto.SplitResponseDto::amount).containsExactly(tuple(2L, 500), tuple(3L, 500));
		assertThat(result.get(1).splits()).extracting(GetExpenseResponseDto.SplitResponseDto::memberId)
			.containsExactly(1L);
		verify(expenseRepository, never()).findAllByTripIdAndDate(any(), any());
	}

	/** 날짜를 주면 그날 조회 쿼리만 호출하고 전체 조회는 호출하지 않는다 */
	@Test
	void getExpensesByDateTest() {
		LocalDate date = LocalDate.of(2026, 12, 14);
		Expense expense = listedExpense(10L, 1L, "라면");
		when(expenseRepository.findAllByTripIdAndDate(1L, date)).thenReturn(List.of(expense));
		when(settlementRepository.findAllByExpenseIdIn(List.of(10L))).thenReturn(List.of());

		List<GetExpenseResponseDto> result = expenseService.getExpenses(1L, 1L, date);

		assertThat(result).hasSize(1);
		assertThat(result.get(0).splits()).isEmpty();
		verify(expenseRepository).findAllByTripIdAndDate(1L, date);
		verify(expenseRepository, never()).findAllByTripId(any());
	}

	/** 지출이 없으면 빈 리스트이고 정산은 조회하지 않는다 */
	@Test
	void getExpensesEmptyTest() {
		when(expenseRepository.findAllByTripId(1L)).thenReturn(List.of());

		assertThat(expenseService.getExpenses(1L, 1L, null)).isEmpty();
		verify(settlementRepository, never()).findAllByExpenseIdIn(any());
	}

	/** 여행 멤버가 아니면 FORBIDDEN이고 지출을 조회하지 않는다 */
	@Test
	void getExpensesNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 3L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> expenseService.getExpenses(3L, 1L, null))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(expenseRepository, never()).findAllByTripId(any());
		verify(expenseRepository, never()).findAllByTripIdAndDate(any(), any());
	}
}
