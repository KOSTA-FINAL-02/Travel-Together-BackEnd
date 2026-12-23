package com.traveltogether.notification.event;

import java.util.List;
import java.util.Map;

/** 저장한 알림을 커밋 뒤에 푸시로 보내려고 발행하는 이벤트 */
public record PushRequestedEvent(List<PushMessage> messages) {

	/**
	 * 회원 한 명에게 보낼 푸시.
	 * data는 앱이 알림을 눌렀을 때 화면을 찾는 값이다 (notification_type, trip_id, 있으면 target_id·notification_id)
	 */
	public record PushMessage(Long memberId, String title, String body, Map<String, Object> data) {
	}
}
