package com.traveltogether.expense.service;

import java.time.LocalDate;
import java.util.List;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.UpdateExpenseRequestDto;
import com.traveltogether.expense.dto.response.GetExpenseResponseDto;
import com.traveltogether.expense.dto.response.GetExpenseSummaryResponseDto;

/** 지출 서비스: 지출 등록·수정·삭제·목록 조회, 예산 입력·수정·조회, 내 지출 요약 조회 */
public interface ExpenseService {

	/**
	 * 지출 등록 및 정산 내역 저장
	 * 결제자는 요청한 회원이다. 멤버별 부담액 목록(합계 = 총액)을 그대로 검증해 저장하며 자동 분배하지 않는다.
	 * 결제자 본인 몫을 뺀 나머지가 Settlement로 저장된다
	 *
	 * @return 등록된 지출 id
	 */
	Long createExpense(Long memberId, Long tripId, CreateExpenseRequestDto requestDto);

	/**
	 * 지출 수정 및 정산 내역 재저장
	 * 여행이 진행 중일 때도 수정은 가능하다. 결제자 본인만 수정할 수 있다
	 *
	 * @return 수정된 지출 id
	 */
	Long updateExpense(Long memberId, Long tripId, Long expenseId, UpdateExpenseRequestDto requestDto);

	/**
	 * 지출 삭제
	 * 결제자 본인만 삭제할 수 있다. 정산은 여행이 끝난 뒤에 하므로 시작일 제한은 없다
	 */
	void deleteExpense(Long memberId, Long tripId, Long expenseId);

	/**
	 * 여행 지출 내역 목록 조회(지출별 인원 분배 포함)
	 * 여행의 현재 멤버가 아니면 FORBIDDEN 예외가 난다. date가 null이면 전체, 있으면 그날 지출만 조회한다.
	 * 결과가 없으면 빈 리스트를 반환한다
	 *
	 * @param date 조회할 날짜(yyyy-MM-dd), 전체 조회면 null
	 */
	List<GetExpenseResponseDto> getExpenses(Long memberId, Long tripId, LocalDate date);



	/**
	 * 여행 본인 예산 입력·수정
	 * 여행의 현재 멤버가 아니면 FORBIDDEN 예외가 난다
	 *
	 * @return 저장된 예산
	 */
	int updateBudget(Long memberId, Long tripId, int budget);

	/**
	 * 여행 본인 예산 조회
	 * 여행의 현재 멤버가 아니면 FORBIDDEN 예외가 난다. 예산을 입력한 적이 없으면 0이다
	 */
	int getBudget(Long memberId, Long tripId);

	/**
	 * 내 지출 요약 조회(내가 쓴 돈, 나의 총 예산, 예산 대비 사용 비율)
	 * 여행의 현재 멤버가 아니면 FORBIDDEN 예외가 난다.
	 * 내가 쓴 돈은 내가 실제로 부담한 몫으로, 내가 결제한 금액에서 받을 돈을 빼고 보낼 돈을 더해 구한다.
	 * 정산 완료 여부와는 상관없다. 지출이 없으면 0이고, 예산이 0 이하면 사용 비율도 0이다.
	 * 예산을 넘겨 써도 사용 비율은 100%로 자르지 않고 그대로 내려준다
	 *
	 * @return 내가 쓴 돈(spent_amount), 나의 총 예산(budget), 사용 비율(usage_rate)
	 */
	GetExpenseSummaryResponseDto getExpenseSummary(Long memberId, Long tripId);

}
