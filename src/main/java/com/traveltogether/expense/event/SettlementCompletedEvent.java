package com.traveltogether.expense.event;

/**
 * 상대에게서 받을 정산이 완료됨.
 * memberId와 nickname은 완료 처리한(돈을 받은) 사람, targetMemberId는 상대, amount는 이번에 받았다고 확인한 금액이다
 */
public record SettlementCompletedEvent(Long tripId, Long memberId, String nickname, Long targetMemberId, long amount) {
}
