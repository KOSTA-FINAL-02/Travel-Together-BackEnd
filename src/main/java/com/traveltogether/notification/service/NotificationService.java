package com.traveltogether.notification.service;

import java.util.List;

import com.traveltogether.assistant.event.WeatherRecommendedEvent;
import com.traveltogether.chat.event.MessageCreatedEvent;
import com.traveltogether.expense.event.ExpenseCreatedEvent;
import com.traveltogether.expense.event.SettlementCompletedEvent;
import com.traveltogether.notification.dto.request.ReadNotificationsRequestDto;
import com.traveltogether.notification.dto.response.GetNotificationResponseDto;
import com.traveltogether.notification.event.PushRequestedEvent.PushMessage;
import com.traveltogether.vote.event.VoteCreatedEvent;

public interface NotificationService {

	/** 내 알림 목록. 최신순이고, 마지막 알림의 id를 다음 before_id로 쓴다 */
	List<GetNotificationResponseDto> getNotifications(Long memberId, Long beforeId, int size);

	/** 알림 읽음 처리. 내 알림이 아니면 NOTIFICATION_NOT_FOUND */
	void readNotification(Long memberId, Long notificationId);

	/** 한 여행의 같은 종류 알림 중 안 읽은 내 알림을 모두 읽음 처리한다. 없으면 아무것도 바꾸지 않는다 */
	void readNotifications(Long memberId, ReadNotificationsRequestDto requestDto);

	/** 투표를 만든 사람을 뺀 여행 멤버 모두에게 알림을 남긴다 */
	void createVoteNotifications(VoteCreatedEvent event);

	/** 보낼 돈이 생긴 멤버에게 금액과 함께 알림을 남긴다 */
	void createExpenseNotifications(ExpenseCreatedEvent event);

	/** 정산 상대에게 알림을 남긴다. 상대가 여행을 나갔으면 남기지 않는다 */
	void createSettlementNotification(SettlementCompletedEvent event);

	/** AI 비서의 날씨 추천을 받은 멤버에게 알림을 남긴다 */
	void createWeatherNotifications(WeatherRecommendedEvent event);

	/** 여행을 나간 회원의 그 여행 알림을 지운다 */
	void deleteNotifications(Long tripId, Long memberId);

	/** 채팅 메시지의 푸시. 보낸 사람과 이 여행방의 채팅 알림을 끈 멤버는 뺀다. SYSTEM 메시지는 보내지 않는다 */
	List<PushMessage> getChatPushMessages(MessageCreatedEvent event);
}
