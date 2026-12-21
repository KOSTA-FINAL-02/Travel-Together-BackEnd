package com.traveltogether.assistant.listener;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.assistant.service.AssistantService;
import com.traveltogether.trip.event.TripMemberLeftEvent;

import lombok.RequiredArgsConstructor;

/** 더 쓸 수 없는 비서 대화를 지운다 */
@Component
@RequiredArgsConstructor
public class AssistantSessionCleaner {

	private final AssistantService assistantService;

	/** 탈퇴·강퇴와 같은 트랜잭션에서 지워 둘 중 하나만 반영되지 않게 한다 */
	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void deleteOnLeave(TripMemberLeftEvent event) {
		assistantService.deleteAssistantMessages(event.memberId(), event.tripId());
	}

	/** 매일 새벽 4시에 보존 기한(spring.ai.session.time-to-live)이 지난 대화를 지운다 */
	@Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
	public void deleteExpired() {
		assistantService.deleteExpiredAssistantMessages();
	}
}
