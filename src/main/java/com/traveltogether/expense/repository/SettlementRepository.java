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
	 * 지출을 지우기 전에 호출하며, 벌크 DELETE라 DB에 즉시 반영된다.
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from Settlement s where s.expense.id = :expenseId")
	void deleteByExpenseId(@Param("expenseId") Long expenseId);

	/** 이 지출에 완료 처리된 정산이 하나라도 있는지 확인 */
	boolean existsByExpenseIdAndEndedAtIsNotNull(Long expenseId);

	/** 여러 지출의 정산 내역을 한 번에 조회(id 오름차순). 분담자 닉네임용으로 member를 함께 가져온다 */
	@Query("select s from Settlement s join fetch s.member where s.expense.id in :expenseIds order by s.id asc")
	List<Settlement> findAllByExpenseIdIn(@Param("expenseIds") Collection<Long> expenseIds);

	/** 이 여행에서 내가 보내거나 받는 정산 전체. 같은 지출의 분담자 순서가 흔들리지 않도록 마지막은 정산 id로 정렬한다 */
	@Query("select s from Settlement s join fetch s.member join fetch s.expense e join fetch e.member "
		+ "where e.trip.id = :tripId and (s.member.id = :memberId or e.member.id = :memberId) "
		+ "order by e.date asc nulls last, e.id asc, s.id asc")
	List<Settlement> findAllByTripIdAndMemberId(@Param("tripId") Long tripId, @Param("memberId") Long memberId);

	/**
	 * 받을 돈: 내가 결제한 지출에 붙은 다른 사람들의 정산 합계.
	 * 결제자 본인 몫은 정산 행으로 저장하지 않으므로 별도로 빼지 않는다. 정산 완료 여부는 조건에 넣지 않으며, 없으면 0이다
	 */
	@Query("select coalesce(sum(s.amount), 0L) from Settlement s "
		+ "where s.expense.trip.id = :tripId and s.expense.member.id = :memberId")
	Long sumReceivableByTripIdAndMemberId(@Param("tripId") Long tripId, @Param("memberId") Long memberId);

	/** 보낼 돈: 내가 다른 결제자에게 보내야 할 정산 합계. 정산 완료 여부는 조건에 넣지 않으며, 없으면 0이다 */
	@Query("select coalesce(sum(s.amount), 0L) from Settlement s "
		+ "where s.expense.trip.id = :tripId and s.member.id = :memberId")
	Long sumPayableByTripIdAndMemberId(@Param("tripId") Long tripId, @Param("memberId") Long memberId);

}
