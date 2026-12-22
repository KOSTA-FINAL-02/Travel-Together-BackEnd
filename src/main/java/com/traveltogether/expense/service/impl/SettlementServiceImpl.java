package com.traveltogether.expense.service.impl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.expense.dto.response.GetSettlementResponseDto;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.repository.SettlementRepository;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

/** 정산 목록 조회 구현 */
@Service
@RequiredArgsConstructor
public class SettlementServiceImpl implements SettlementService {

	/** 여행 멤버 확인을 맡는 trip 도메인 서비스 */
	private final TripMemberService tripMemberService;
	private final SettlementRepository settlementRepository;

	@Override
	@Transactional(readOnly = true)
	public List<GetSettlementResponseDto> getSettlements(Long memberId, Long tripId) {
		tripMemberService.getActiveTripMember(tripId, memberId);

		// 상대 id로 묶는다. LinkedHashMap이라 조회 순서(지출 날짜순)에서 먼저 나온 상대가 앞에 온다
		return settlementRepository.findAllByTripIdAndMemberId(tripId, memberId).stream()
			.collect(Collectors.groupingBy(settlement -> getCounterpart(memberId, settlement).getId(),
				LinkedHashMap::new, Collectors.toList()))
			.values().stream()
			.map(settlements -> GetSettlementResponseDto.of(memberId,
				getCounterpart(memberId, settlements.getFirst()), settlements))
			.toList();
	}

	/** 내가 결제자면 상대는 보내는 사람이고, 아니면 결제자다 */
	private Member getCounterpart(Long memberId, Settlement settlement) {
		Member payer = settlement.getExpense().getMember();
		return payer.getId().equals(memberId) ? settlement.getMember() : payer;
	}
}
