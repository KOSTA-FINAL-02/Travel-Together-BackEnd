package com.traveltogether.chat.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.AbstractBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SubscriptionRegistry;
import org.springframework.messaging.simp.user.SimpSession;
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
	/** 나가기·강퇴 때 구독을 지울 여행방 주소의 끝부분. 다른 도메인의 실시간 주소가 생기면 더한다. 예: /courses */
	private static final List<String> TRIP_TOPIC_SUFFIXES = List.of(MESSAGE_TOPIC_SUFFIX);

	private final MessageRepository messageRepository;
	private final TripMemberService tripMemberService;
	private final ApplicationEventPublisher eventPublisher;
	private final SimpMessageSendingOperations messagingTemplate;
	/** 연결 중인 회원과 세션·구독 목록. 회원 이름은 회원 id다 */
	private final SimpUserRegistry userRegistry;
	/** 브로커로 바로 가는 채널. 필드 이름으로 WebSocket 설정의 brokerChannel 빈을 주입받는다 */
	private final MessageChannel brokerChannel;
	/** 메모리 브로커. 실제 배달 기준인 구독 목록을 조회한다. 필드 이름으로 simpleBrokerMessageHandler 빈을 주입받는다 */
	private final AbstractBrokerMessageHandler simpleBrokerMessageHandler;

	/** 저장한 메시지를 커밋 뒤에 보내려고 발행하는 이벤트 */
	public record MessageCreatedEvent(Long tripId, GetMessageResponseDto message) {
	}

	/** 나가기·강퇴가 커밋된 뒤 구독을 지우려고 발행하는 이벤트 */
	public record SubscriptionsDeletedEvent(Long tripId, Long memberId) {
	}

	/** 브로커에서 지울 구독 하나. 브로커는 연결 id와 구독 id로 구독을 구분한다 */
	private record BrokerSubscription(String sessionId, String subscriptionId) {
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
	 * 연결은 CONNECT 때 SimpUserRegistry에 기록되지만, 구독은 브로커 등록보다 늦게 기록될 수 있다.
	 * 그래서 회원의 연결 id만 SimpUserRegistry에서 가져오고, 구독은 실제 배달 기준인 브로커 구독 목록에서 찾는다.
	 * 클라이언트가 보내는 UNSUBSCRIBE와 같은 메시지를 서버가 만들어 브로커에 넣는다
	 */
	@TransactionalEventListener(fallbackExecution = true)
	public void unsubscribe(SubscriptionsDeletedEvent event) {
		SimpUser user = userRegistry.getUser(String.valueOf(event.memberId()));
		if (user == null) {
			return;
		}
		Set<String> sessionIds = user.getSessions().stream().map(SimpSession::getId).collect(Collectors.toSet());
		// 해제하면 브로커 구독 목록이 바로 바뀌므로, 지울 구독(연결 id, 구독 id)을 먼저 모아 둔다.
		List<BrokerSubscription> targets = new ArrayList<>();
		for (String suffix : TRIP_TOPIC_SUFFIXES) {
			subscriptionRegistry().findSubscriptions(destinationMessage(TRIP_TOPIC_PREFIX + event.tripId() + suffix))
				.forEach((sessionId, subscriptionIds) -> {
					if (sessionIds.contains(sessionId)) {
						subscriptionIds.forEach(id -> targets.add(new BrokerSubscription(sessionId, id)));
					}
				});
		}
		for (BrokerSubscription target : targets) {
			SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.UNSUBSCRIBE);
			accessor.setSessionId(target.sessionId());
			accessor.setSubscriptionId(target.subscriptionId());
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

	private SubscriptionRegistry subscriptionRegistry() {
		if (!(simpleBrokerMessageHandler instanceof SimpleBrokerMessageHandler simpleBroker)) {
			throw new IllegalStateException("메모리 브로커(enableSimpleBroker)에서만 구독 목록을 조회할 수 있습니다.");
		}
		return simpleBroker.getSubscriptionRegistry();
	}

	/** 브로커 구독 목록 조회용 메시지. 조회는 MESSAGE 타입과 주소만 본다 */
	private org.springframework.messaging.Message<byte[]> destinationMessage(String destination) {
		SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
		accessor.setDestination(destination);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}

	private GetMessageResponseDto publish(Long tripId, Message message) {
		GetMessageResponseDto response = GetMessageResponseDto.from(message);
		eventPublisher.publishEvent(new MessageCreatedEvent(tripId, response));
		return response;
	}
}
