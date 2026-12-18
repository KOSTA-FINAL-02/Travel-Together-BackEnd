package com.traveltogether.expense.service.impl;

import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExpenseServiceImpl implements ExpenseService {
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
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		tripMember.updateBudget(budget);
		return tripMember.getBudget();
	}
}
