package com.traveltogether.expense.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.expense.entity.Settlement;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {

	/**
	 * 특정 지출에 연결된 정산 내역 벌크 삭제.
	 * IDENTITY 키의 INSERT가 지연 DELETE보다 먼저 실행되어 (expense_id, member_id) UNIQUE 제약에 걸리는 것을 막기 위해
	 * 벌크 DELETE로 DB에 즉시 반영한다.
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from Settlement s where s.expense.id = :expenseId")
	void deleteByExpenseId(@Param("expenseId") Long expenseId);

}
