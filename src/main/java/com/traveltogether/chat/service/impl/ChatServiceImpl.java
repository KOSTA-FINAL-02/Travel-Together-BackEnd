package com.traveltogether.chat.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.user.SimpSubscription;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.DeleteSubscriptionsResponseDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.entity.Message;
import com.traveltogether.chat.repository.MessageRepository;
import com.traveltogether.chat.service.ChatService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

	private static final String TRIP_TOPIC_PREFIX = "/topic/trips/";
	private static final String MESSAGE_TOPIC_SUFFIX = "/messages";
	private static final String ERROR_QUEUE = "/queue/errors";
	private static final int MAX_SIZE = 100;

	private final MessageRepository messageRepository;
	private final TripMemberService tripMemberService;
	private final ApplicationEventPublisher eventPublisher;
	private final SimpMessageSendingOperations messagingTemplate;
	/** 연결 중인 회원과 세션·구독 목록. 회원 이름은 회원 id다 */
	private final SimpUserRegistry userRegistry;
	/** 브로커로 바로 가는 채널. 필드 이름으로 WebSocket 설정의 brokerChannel 빈을 주입받는다 */
	private final MessageChannel brokerChannel;

	/** 저장한 메시지를 커밋 뒤에 보내려고 발행하는 이벤트 */
	public record MessageCreatedEvent(Long tripId, GetMessageResponseDto message) {
	}

	/** 나가기·강퇴가 커밋된 뒤 구독을 지우려고 발행하는 이벤트 */
	public record SubscriptionsDeletedEvent(Long tripId, Long memberId) {
	}

	@Override
	@Transactional
	public GetMessageResponseDto createMessage(Long memberId, Long tripId, CreateMessageRequestDto request) {
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		Message message = messageRepository.save(
			Message.createText(tripMember.getTrip(), tripMember.getMember(), request.content()));
		return publish(tripId, message);
	}

	@Override
	@Transactional(readOnly = true)
	public List<GetMessageResponseDto> getMessages(Long memberId, Long tripId, Long beforeId, int size) {
		if (size < 1 || size > MAX_SIZE) {
			throw new CustomException(ErrorCode.INVALID_INPUT);
		}
		tripMemberService.getActiveTripMember(tripId, memberId);
		List<Message> messages = beforeId == null
			? messageRepository.findByTripIdOrderByIdDesc(tripId, Limit.of(size))
			: messageRepository.findByTripIdAndIdLessThanOrderByIdDesc(tripId, beforeId, Limit.of(size));
		// 최근 것부터 잘라 왔으므로 화면 순서(오래된→최신)로 뒤집는다.
		List<GetMessageResponseDto> result = new ArrayList<>(
			messages.stream().map(GetMessageResponseDto::from).toList());
		Collections.reverse(result);
		return result;
	}

	@Override
	@Transactional
	public void createSystemMessage(Trip trip, String content) {
		Message message = messageRepository.save(Message.createSystem(trip, content));
		publish(trip.getId(), message);
	}

	@Override
	public void deleteSubscriptions(Long tripId, Long memberId) {
		eventPublisher.publishEvent(new SubscriptionsDeletedEvent(tripId, memberId));
	}

	/**
	 * 그 회원의 여행방 구독을 브로커에서 지우고 본인에게 알린다.
	 * 클라이언트가 보내는 UNSUBSCRIBE와 같은 메시지를 서버가 만들어 브로커에 넣는다
	 */
	@TransactionalEventListener(fallbackExecution = true)
	public void unsubscribe(SubscriptionsDeletedEvent event) {
		SimpUser user = userRegistry.getUser(String.valueOf(event.memberId()));
		if (user == null) {
			return;
		}
		// 채팅뿐 아니라 이 여행의 다른 실시간 주소(/topic/trips/{trip_id}/...) 구독도 함께 지운다.
		String tripPrefix = TRIP_TOPIC_PREFIX + event.tripId() + "/";
		// 해제해도 레지스트리가 바로 바뀌지 않을 수 있어, 지울 구독을 먼저 모아 둔다.
		List<SimpSubscription> subscriptions = user.getSessions().stream()
			.flatMap(session -> session.getSubscriptions().stream())
			.filter(subscription -> subscription.getDestination() != null
				&& subscription.getDestination().startsWith(tripPrefix))
			.toList();
		for (SimpSubscription subscription : subscriptions) {
			SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.UNSUBSCRIBE);
			accessor.setSessionId(subscription.getSession().getId());
			accessor.setSubscriptionId(subscription.getId());
			accessor.setLeaveMutable(true);
			brokerChannel.send(MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders()));
		}
		ErrorCode errorCode = ErrorCode.REMOVED_FROM_TRIP;
		messagingTemplate.convertAndSendToUser(user.getName(), ERROR_QUEUE, new BaseResponseDto<>(
			errorCode.getCode(), errorCode.getMessage(), DeleteSubscriptionsResponseDto.of(event.tripId())));
	}

	/** 커밋된 메시지를 여행방 구독자에게 보낸다. 커밋 전에 보내면 롤백된 메시지가 나갈 수 있다 */
	@TransactionalEventListener
	public void sendMessage(MessageCreatedEvent event) {
		messagingTemplate.convertAndSend(TRIP_TOPIC_PREFIX + event.tripId() + MESSAGE_TOPIC_SUFFIX, event.message());
	}

	private GetMessageResponseDto publish(Long tripId, Message message) {
		GetMessageResponseDto response = GetMessageResponseDto.from(message);
		eventPublisher.publishEvent(new MessageCreatedEvent(tripId, response));
		return response;
	}
}
