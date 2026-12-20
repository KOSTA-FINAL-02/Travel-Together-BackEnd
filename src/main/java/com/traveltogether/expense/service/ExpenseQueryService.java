package com.traveltogether.expense.service;

/** 지출 조회 서비스: 다른 도메인(course)이 지출 여부를 확인할 때 쓴다. ExpenseService가 course를 쓰므로, 순환 참조를 피하려고 따로 둔다 */
public interface ExpenseQueryService {

	/**
	 * 코스 장소에 연결된 지출이 있는지 확인 - course 도메인의 코스 장소 삭제에서 호출
	 * 지출이 연결된 장소는 삭제를 거절한다. 장소를 지울 때 DB의 CASCADE로 결제자 확인 없이 지출·정산이 지워지는 것을 막기 위해서다.
	 * 여행 멤버 확인과 장소 확인은 호출하는 쪽(코스)이 먼저 끝내므로 여기서는 하지 않고, 예외도 던지지 않는다
	 *
	 * @return 연결된 지출이 하나라도 있으면 true
	 */
	boolean existsExpenseByCoursePlaceId(Long coursePlaceId);
}
