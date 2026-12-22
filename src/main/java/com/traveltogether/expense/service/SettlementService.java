package com.traveltogether.expense.service;

import java.util.List;

import com.traveltogether.expense.dto.response.GetSettlementResponseDto;

/** 정산 서비스: 내 정산 목록 조회 */
public interface SettlementService {

	/**
	 * 이 여행에서 내가 주고받을 정산을 상대별로 묶어 조회
	 * 여행의 현재 멤버가 아니면 FORBIDDEN 예외가 난다. 정산이 없으면 빈 리스트를 반환한다.
	 * 정산 행을 기준으로 만들어, 여행에서 나간 상대의 내역도 포함한다
	 */
	List<GetSettlementResponseDto> getSettlements(Long memberId, Long tripId);
}
