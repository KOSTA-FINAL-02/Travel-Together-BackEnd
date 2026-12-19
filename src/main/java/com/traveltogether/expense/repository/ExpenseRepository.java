package com.traveltogether.expense.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.expense.entity.Expense;

import jakarta.persistence.LockModeType;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

	/** 특정 여행에 속한 지출 단건 조회 */
	Optional<Expense> findByIdAndTripId(Long expenseId, Long tripId);

	/**
	 * 수정·삭제 직렬화를 위한 비관적 쓰기 락 조회.
	 * 부모 지출 필드가 바뀌지 않더라도 동일 지출의 동시 정산 교체가 겹치지 않도록 부모 행을 잠근다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Expense e where e.id = :expenseId and e.trip.id = :tripId")
	Optional<Expense> findByIdAndTripIdForUpdate(@Param("expenseId") Long expenseId, @Param("tripId") Long tripId);

}
