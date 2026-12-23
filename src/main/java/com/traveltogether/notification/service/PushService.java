package com.traveltogether.notification.service;

import java.time.LocalDateTime;
import java.util.List;

import com.traveltogether.notification.event.PushRequestedEvent.PushMessage;

public interface PushService {

	/** 회원의 모든 기기로 푸시를 보낸다. 실패는 로그만 남기고 다시 보내지 않는다 */
	void sendPushMessages(List<PushMessage> messages);

	/** 보낸 지 15분이 지난 푸시의 최종 결과를 확인해, 더 쓸 수 없는 토큰을 지운다 */
	void checkReceipts(LocalDateTime now);
}
