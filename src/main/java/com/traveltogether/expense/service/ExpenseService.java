package com.traveltogether.expense.service;

import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;

/** 지출 서비스: 예산 입력·수정 */
public interface ExpenseService {

	/**
	 * 지출 등록 및 정산 자동 분배
	 * 결제자는 요청한 회원이다. 분담자를 생략하면 여행의 현재 멤버 전체로 1/N 분배하고,
	 * 결제자 본인 몫을 뺀 나머지가 Settlement로 저장된다
	 *
	 * @return 등록된 지출 id
	 */
	Long createExpense(Long memberId, Long tripId, CreateExpenseRequestDto requestDto);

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

}
