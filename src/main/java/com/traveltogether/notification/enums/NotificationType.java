package com.traveltogether.notification.enums;

public enum NotificationType {
	/** 새 투표. target_id는 투표 id */
	VOTE_CREATED,
	/** 보낼 돈이 생긴 지출. target_id는 지출 id */
	EXPENSE_CREATED,
	/** 정산 완료. target_id는 없다 */
	SETTLEMENT_COMPLETED,
	/** 날씨 때문에 AI 비서가 추천한 실내 장소. target_id는 일차(course) id */
	WEATHER_RECOMMENDED,
	/** 채팅 메시지. 푸시로만 보내고 알림 목록에는 저장하지 않는다 */
	CHAT_MESSAGE
}
