package com.traveltogether.expense.repository;

import java.util.Collection;
import java.util.List;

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

	/** 여러 지출의 정산 내역을 한 번에 조회(id 오름차순). 분담자 닉네임용으로 member를 함께 가져온다 */
	@Query("select s from Settlement s join fetch s.member where s.expense.id in :expenseIds order by s.id asc")
	List<Settlement> findAllByExpenseIdIn(@Param("expenseIds") Collection<Long> expenseIds);

}
