package com.traveltogether.expense.service;

import java.util.List;

import com.traveltogether.expense.dto.response.GetSettlementResponseDto;

/** 정산 서비스: 내 정산 목록 조회, 정산 완료·되돌리기 */
public interface SettlementService {

	/**
	 * 이 여행에서 내가 주고받을 정산을 상대별로 묶어 조회
	 * 여행의 현재 멤버가 아니면 FORBIDDEN 예외가 난다. 정산이 없으면 빈 리스트를 반환한다.
	 * 정산 행을 기준으로 만들어, 여행에서 나간 상대의 내역도 포함한다
	 */
	List<GetSettlementResponseDto> getSettlements(Long memberId, Long tripId);

	/**
	 * 상대와의 정산 완료 처리(completed=true) 또는 되돌리기(false)
	 * 내가 받을(결제한) 행만 바꾸고, 내가 보낼 행은 그대로 둔다. 받을 행이 하나도 없으면 FORBIDDEN이다.
	 * 단, 상대가 여행에서 나갔으면 완료할 때 양방향 행을 모두 닫는다. 예전 상계로 함께 닫힌 행은 함께 되돌리되,
	 * 내가 차액을 보낸 상계는 되돌리지 않는다. 되돌릴 수 있는 완료가 하나도 없으면 FORBIDDEN이다
	 * 상대와의 정산이 없으면 SETTLEMENT_NOT_FOUND이고, 이미 요청한 상태면 아무것도 바꾸지 않고 성공한다.
	 * 되돌리기는 상대도 여행의 현재 멤버여야 한다
	 */
	void updateSettlement(Long memberId, Long tripId, Long targetMemberId, boolean completed);
}
