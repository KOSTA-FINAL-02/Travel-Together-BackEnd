package com.traveltogether.expense.service;

/** 지출 서비스: 예산 입력·수정 */
public interface ExpenseService {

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
