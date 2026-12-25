package com.traveltogether.chat.enums;

/**
 * 채팅 메시지 종류. SYSTEM은 여행 참여·나가기처럼 서버가 남기는 알림으로, 보낸 회원이 없다.
 * VOTE는 투표를 만들면 만든 사람 이름으로 남는 투표 카드로, 내용은 투표 제목이다
 */
public enum MessageType {
	TEXT,
	SYSTEM,
	VOTE
}
