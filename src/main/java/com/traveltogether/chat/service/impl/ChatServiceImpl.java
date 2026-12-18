package com.traveltogether.chat.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.entity.Message;
import com.traveltogether.chat.repository.MessageRepository;
import com.traveltogether.chat.service.ChatService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

	private static final String TRIP_TOPIC_PREFIX = "/topic/trips/";
	private static final String MESSAGE_TOPIC_SUFFIX = "/messages";
	private static final int MAX_SIZE = 100;

	private final MessageRepository messageRepository;
	private final TripMemberService tripMemberService;
	private final ApplicationEventPublisher eventPublisher;
	private final SimpMessageSendingOperations messagingTemplate;

	/** 저장한 메시지를 커밋 뒤에 보내려고 발행하는 이벤트 */
	public record MessageCreatedEvent(Long tripId, GetMessageResponseDto message) {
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
