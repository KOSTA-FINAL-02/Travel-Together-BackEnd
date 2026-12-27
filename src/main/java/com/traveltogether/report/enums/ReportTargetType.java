package com.traveltogether.report.enums;

/** 신고할 수 있는 글의 종류 */
public enum ReportTargetType {
	/** 장소 후기 */
	REVIEW,
	/** 여행방 채팅과 투표 카드 */
	MESSAGE,
	/** AI 비서의 답. 앱이 방금 받은 답에는 id가 없어 내용을 함께 받는다 */
	ASSISTANT_MESSAGE
}
