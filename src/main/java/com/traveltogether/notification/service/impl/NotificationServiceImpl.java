package com.traveltogether.notification.service.impl;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.assistant.event.WeatherRecommendedEvent;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.enums.MessageType;
import com.traveltogether.chat.event.MessageCreatedEvent;
import com.traveltogether.expense.event.ExpenseCreatedEvent;
import com.traveltogether.expense.event.SettlementCompletedEvent;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.service.MemberBlockService;
import com.traveltogether.notification.dto.request.ReadNotificationsRequestDto;
import com.traveltogether.notification.dto.response.GetNotificationResponseDto;
import com.traveltogether.notification.entity.Notification;
import com.traveltogether.notification.enums.NotificationType;
import com.traveltogether.notification.event.PushRequestedEvent;
import com.traveltogether.notification.event.PushRequestedEvent.PushMessage;
import com.traveltogether.notification.repository.NotificationRepository;
import com.traveltogether.notification.service.NotificationService;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.vote.event.VoteCreatedEvent;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

	private static final int MAX_SIZE = 100;
	/** 푸시에 보여 줄 채팅 글자 수. Expo의 크기 제한(4KiB)을 넘지 않게 자른다 */
	private static final int CHAT_PREVIEW_LENGTH = 100;

	private final NotificationRepository notificationRepository;
	private final TripMemberService tripMemberService;
	private final MemberBlockService memberBlockService;
	private final ApplicationEventPublisher eventPublisher;

	@Override
	@Transactional(readOnly = true)
	public List<GetNotificationResponseDto> getNotifications(Long memberId, Long beforeId, int size) {
		if (size < 1 || size > MAX_SIZE) {
			throw new CustomException(ErrorCode.INVALID_INPUT);
		}
		List<Notification> notifications = beforeId == null
			? notificationRepository.findByMemberIdOrderByIdDesc(memberId, Limit.of(size))
			: notificationRepository.findByMemberIdAndIdLessThanOrderByIdDesc(memberId, beforeId, Limit.of(size));
		return notifications.stream().map(GetNotificationResponseDto::from).toList();
	}

	@Override
	@Transactional
	public void readNotification(Long memberId, Long notificationId) {
		notificationRepository.findByIdAndMemberId(notificationId, memberId)
			.orElseThrow(() -> new CustomException(ErrorCode.NOTIFICATION_NOT_FOUND))
			.read(LocalDateTime.now());
	}

	@Override
	@Transactional
	public void readNotifications(Long memberId, ReadNotificationsRequestDto requestDto) {
		notificationRepository.readByTripIdAndType(memberId, requestDto.tripId(), requestDto.notificationType(),
			LocalDateTime.now());
	}

	@Override
	@Transactional
	public void createVoteNotifications(VoteCreatedEvent event) {
		String content = "%s님이 투표를 만들었습니다: %s".formatted(event.nickname(), event.title());
		create(getReceivers(event.tripId(), event.memberId()), NotificationType.VOTE_CREATED, event.voteId(),
			receiver -> content);
	}

	@Override
	@Transactional
	public void createExpenseNotifications(ExpenseCreatedEvent event) {
		String title = event.title() == null || event.title().isBlank() ? "" : ": " + event.title();
		List<TripMember> receivers = getReceivers(event.tripId(), event.memberId()).stream()
			.filter(receiver -> event.amounts().containsKey(receiver.getMember().getId()))
			.toList();
		create(receivers, NotificationType.EXPENSE_CREATED, event.expenseId(),
			receiver -> "%s님이 지출을 등록했습니다%s (보낼 돈 %,d원)".formatted(event.nickname(), title,
				event.amounts().get(receiver.getMember().getId())));
	}

	@Override
	@Transactional
	public void createSettlementNotification(SettlementCompletedEvent event) {
		String content = "%s님이 받을 정산을 완료했습니다 (%,d원)".formatted(event.nickname(), event.amount());
		List<TripMember> receivers = getReceivers(event.tripId(), event.memberId()).stream()
			.filter(receiver -> receiver.getMember().getId().equals(event.targetMemberId()))
			.toList();
		create(receivers, NotificationType.SETTLEMENT_COMPLETED, null, receiver -> content);
	}

	@Override
	@Transactional
	public void createWeatherNotifications(WeatherRecommendedEvent event) {
		List<TripMember> receivers = tripMemberService.getActiveTripMembers(event.tripId()).stream()
			.filter(receiver -> receiver.getMember().getId().equals(event.memberId()))
			.toList();
		create(receivers, NotificationType.WEATHER_RECOMMENDED, event.courseId(), receiver -> event.content());
	}

	@Override
	@Transactional
	public void deleteNotifications(Long tripId, Long memberId) {
		notificationRepository.deleteByTripIdAndMemberId(tripId, memberId);
	}

	@Override
	@Transactional(readOnly = true)
	public List<PushMessage> getChatPushMessages(MessageCreatedEvent event) {
		GetMessageResponseDto message = event.message();
		if (message.messageType() != MessageType.TEXT) {
			return List.of();
		}
		String preview = preview(message.content());
		// 앱이 채팅에서 숨기는 메시지이므로 푸시로도 보이지 않게 한다
		Set<Long> blockerIds = memberBlockService.getBlockerIds(message.memberId());
		return getReceivers(event.tripId(), message.memberId()).stream()
			.filter(TripMember::isChatNotificationEnabled)
			.filter(receiver -> !blockerIds.contains(receiver.getMember().getId()))
			.map(receiver -> new PushMessage(receiver.getMember().getId(), message.nickname(),
				receiver.getTrip().getTripName() + "\n" + preview,
				createData(NotificationType.CHAT_MESSAGE, event.tripId(), null, null)))
			.toList();
	}

	/** 행동한 본인을 뺀 여행의 현재 멤버 */
	private List<TripMember> getReceivers(Long tripId, Long actorId) {
		return tripMemberService.getActiveTripMembers(tripId).stream()
			.filter(tripMember -> !tripMember.getMember().getId().equals(actorId))
			.toList();
	}

	/** 알림을 저장하고, 커밋되면 푸시로 나가도록 이벤트를 남긴다 */
	private void create(List<TripMember> receivers, NotificationType type, Long targetId,
		Function<TripMember, String> content) {
		if (receivers.isEmpty()) {
			return;
		}
		List<Notification> notifications = notificationRepository.saveAll(receivers.stream()
			.map(receiver -> Notification.builder()
				.member(receiver.getMember())
				.trip(receiver.getTrip())
				.notificationType(type)
				.targetId(targetId)
				.content(content.apply(receiver))
				.build())
			.toList());
		eventPublisher.publishEvent(new PushRequestedEvent(notifications.stream()
			.map(notification -> new PushMessage(notification.getMember().getId(),
				notification.getTrip().getTripName(), notification.getContent(),
				createData(type, notification.getTrip().getId(), targetId, notification.getId())))
			.toList()));
	}

	/** 없는 값은 넣지 않는다 */
	private Map<String, Object> createData(NotificationType type, Long tripId, Long targetId, Long notificationId) {
		Map<String, Object> data = new HashMap<>();
		data.put("notification_type", type.name());
		data.put("trip_id", tripId);
		if (targetId != null) {
			data.put("target_id", targetId);
		}
		if (notificationId != null) {
			data.put("notification_id", notificationId);
		}
		return data;
	}

	/** 이모지가 반으로 잘리지 않게 글자(코드 포인트) 단위로 자른다 */
	private String preview(String content) {
		if (content.codePointCount(0, content.length()) <= CHAT_PREVIEW_LENGTH) {
			return content;
		}
		return content.substring(0, content.offsetByCodePoints(0, CHAT_PREVIEW_LENGTH)) + "…";
	}
}
