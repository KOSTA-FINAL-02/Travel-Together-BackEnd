package com.traveltogether.expense.service.impl;

import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 예산 입력·수정 구현. 멤버 조회는 trip 도메인의 Service를 거치고 Repository는 직접 쓰지 않는다 */
@Service
@RequiredArgsConstructor
public class ExpenseServiceImpl implements ExpenseService {
	/** 여행 멤버 조회를 맡는 trip 도메인 서비스 */
	private final TripMemberService tripMemberService;

	/**
	 * 여행 본인 예산 입력·수정
	 *
	 * @param memberId
	 * @param tripId
	 * @param budget
	 */
	@Override
	@Transactional
	public int updateBudget(Long memberId, Long tripId, int budget) {
		// 나가지 않은 현재 멤버만 조회된다. 아니면 여기서 FORBIDDEN 예외가 난다
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		// save 호출 없이도 트랜잭션이 끝날 때 변경된 값이 DB에 반영된다(변경 감지)
		tripMember.updateBudget(budget);
		return tripMember.getBudget();
	}

	/**
	 * 여행 본인 예산 조회
	 *
	 * @param memberId
	 * @param tripId
	 */
	@Override
	@Transactional(readOnly = true)
	public int getBudget(Long memberId, Long tripId) {
		return tripMemberService.getActiveTripMember(tripId, memberId).getBudget();
	}
}
