package com.traveltogether.expense.event;

import java.util.Map;

/**
 * 지출이 등록됨. memberId와 nickname은 결제자다.
 * amounts는 결제자에게 보낼 돈이 생긴 회원 id -> 금액이고, 결제자 본인과 0원은 없다. title은 null일 수 있다
 */
public record ExpenseCreatedEvent(Long tripId, Long expenseId, Long memberId, String nickname, String title,
	Map<Long, Integer> amounts) {

	/** 이벤트를 남긴 뒤 바깥에서 바꿔도 내용이 바뀌지 않게 복사한다 */
	public ExpenseCreatedEvent {
		amounts = Map.copyOf(amounts);
	}
}
