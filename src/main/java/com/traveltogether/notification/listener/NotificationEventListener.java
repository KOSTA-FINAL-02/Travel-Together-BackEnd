package com.traveltogether.notification.listener;

import java.time.LocalDateTime;

import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.assistant.event.WeatherRecommendedEvent;
import com.traveltogether.chat.event.MessageCreatedEvent;
import com.traveltogether.expense.event.ExpenseCreatedEvent;
import com.traveltogether.expense.event.SettlementCompletedEvent;
import com.traveltogether.global.config.AsyncConfig;
import com.traveltogether.member.event.MemberPasswordChangedEvent;
import com.traveltogether.notification.event.PushRequestedEvent;
import com.traveltogether.notification.service.NotificationService;
import com.traveltogether.notification.service.PushService;
import com.traveltogether.notification.service.PushTokenService;
import com.traveltogether.trip.event.TripMemberLeftEvent;
import com.traveltogether.vote.event.VoteCreatedEvent;

import lombok.RequiredArgsConstructor;

/**
 * 다른 도메인의 이벤트를 받아 알림을 남기고 푸시를 보낸다.
 * 저장·삭제는 원래 작업과 같은 트랜잭션에서 해 둘 중 하나만 반영되지 않게 하고,
 * 푸시는 커밋 뒤 별도 스레드에서 보내 원래 요청이 느려지거나 실패하지 않게 한다
 */
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

	private static final long RECEIPT_CHECK_INTERVAL_MS = 60_000;

	private final NotificationService notificationService;
	private final PushTokenService pushTokenService;
	private final PushService pushService;

	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void createVoteNotifications(VoteCreatedEvent event) {
		notificationService.createVoteNotifications(event);
	}

	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void createExpenseNotifications(ExpenseCreatedEvent event) {
		notificationService.createExpenseNotifications(event);
	}

	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void createSettlementNotification(SettlementCompletedEvent event) {
		notificationService.createSettlementNotification(event);
	}

	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void createWeatherNotifications(WeatherRecommendedEvent event) {
		notificationService.createWeatherNotifications(event);
	}

	/**
	 * 비밀번호를 바꾸면 모든 기기가 로그아웃되므로 푸시도 끊는다. 지금 기기는 앱이 토큰을 다시 등록한다.
	 * 되돌릴 수 없는 Redis 토큰 삭제보다 먼저 실패하도록, 커밋 직전이 아니라 이벤트를 받는 즉시 같은 트랜잭션에서 지운다
	 */
	@EventListener
	public void deletePushTokens(MemberPasswordChangedEvent event) {
		pushTokenService.deletePushTokens(event.memberId());
	}

	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void deleteNotifications(TripMemberLeftEvent event) {
		notificationService.deleteNotifications(event.tripId(), event.memberId());
	}

	@Async(AsyncConfig.PUSH_EXECUTOR)
	@TransactionalEventListener
	public void sendPush(PushRequestedEvent event) {
		pushService.sendPushMessages(event.messages());
	}

	@Async(AsyncConfig.PUSH_EXECUTOR)
	@TransactionalEventListener
	public void sendChatPush(MessageCreatedEvent event) {
		pushService.sendPushMessages(notificationService.getChatPushMessages(event));
	}

	@Async(AsyncConfig.PUSH_EXECUTOR)
	@Scheduled(fixedDelay = RECEIPT_CHECK_INTERVAL_MS)
	public void checkReceipts() {
		pushService.checkReceipts(LocalDateTime.now());
	}
}
