package com.traveltogether.expense.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.expense.entity.Expense;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

	/** 특정 여행에 속한 지출 단건 조회 */
	Optional<Expense> findByIdAndTripId(Long expenseId, Long tripId);

}
