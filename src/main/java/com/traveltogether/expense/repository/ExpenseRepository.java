package com.traveltogether.expense.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.expense.entity.Expense;

import jakarta.persistence.LockModeType;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

	/**
	 * 삭제 직렬화를 위한 비관적 쓰기 락 조회.
	 * 동일 지출의 동시 삭제가 겹치지 않도록 부모 지출 행을 잠근다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Expense e where e.id = :expenseId and e.trip.id = :tripId")
	Optional<Expense> findByIdAndTripIdForUpdate(@Param("expenseId") Long expenseId, @Param("tripId") Long tripId);

	/** 두 사람이 결제한 지출을 id 순으로 잠근다. 지출 삭제와 완료 처리가 겹치지 않게 한다 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Expense e where e.trip.id = :tripId and e.member.id in :memberIds order by e.id asc")
	List<Expense> findAllByTripIdAndMemberIdInForUpdate(@Param("tripId") Long tripId,
		@Param("memberIds") Collection<Long> memberIds);

	/** 여행의 전체 지출 조회(날짜·id 오름차순, 날짜 없는 지출은 맨 뒤). 결제자 닉네임용으로 member를 함께 가져와 N+1을 막는다 */
	@Query("select e from Expense e join fetch e.member where e.trip.id = :tripId "
		+ "order by e.date asc nulls last, e.id asc")
	List<Expense> findAllByTripId(@Param("tripId") Long tripId);

	/** 여행의 특정 날짜(일차) 지출 조회(id 오름차순). 결제자 member를 함께 가져온다 */
	@Query("select e from Expense e join fetch e.member where e.trip.id = :tripId and e.date = :date order by e.id asc")
	List<Expense> findAllByTripIdAndDate(@Param("tripId") Long tripId, @Param("date") LocalDate date);

	/**
	 * 코스 장소에 연결된 지출이 하나라도 있는지 확인한다.
	 * 코스 도메인이 장소를 삭제하기 전에 ExpenseQueryService를 거쳐 호출한다(연결된 지출이 있으면 삭제를 거절).
	 * Expense.coursePlaceId 필드 이름으로 Spring Data가 쿼리를 만든다: select ... where course_place_id = ? limit 1
	 */
	boolean existsByCoursePlaceId(Long coursePlaceId);

	/**
	 * 이 여행에서 내가 결제한 금액 합계. 정산 완료 여부와 상관없다.
	 * 지출이 없으면 null 대신 0을 돌려준다
	 */
	@Query("select coalesce(sum(e.amount), 0L) from Expense e where e.trip.id = :tripId and e.member.id = :memberId")
	Long sumAmountByTripIdAndMemberId(@Param("tripId") Long tripId, @Param("memberId") Long memberId);

}
