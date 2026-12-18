package com.traveltogether.expense.service;

public interface ExpenseService {

	/**
	 * 여행 본인 예산 입력·수정
	 */
	int updateBudget(Long memberId, Long tripId, int budget);

}
