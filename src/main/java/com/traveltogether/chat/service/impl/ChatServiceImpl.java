package com.traveltogether.chat.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.entity.Message;
import com.traveltogether.chat.event.MessageCreatedEvent;
import com.traveltogether.chat.repository.MessageRepository;
import com.traveltogether.chat.service.ChatService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.event.TripMemberJoinedEvent;
import com.traveltogether.trip.event.TripMemberLeftEvent;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;
import com.traveltogether.vote.enums.VoteType;
import com.traveltogether.vote.event.VoteCreatedEvent;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

	private static final String TRIP_TOPIC_PREFIX = "/topic/trips/";
	private static final String MESSAGE_TOPIC_SUFFIX = "/messages";
	private static final int MAX_SIZE = 100;

	private final MessageRepository messageRepository;
	private final TripMemberService tripMemberService;
	private final TripService tripService;
	private final MemberService memberService;
	private final ApplicationEventPublisher eventPublisher;
	private final SimpMessageSendingOperations messagingTemplate;

	@Override
	@Transactional
	public void createMessage(Long memberId, Long tripId, CreateMessageRequestDto request) {
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		Message message = messageRepository.save(
			Message.createText(tripMember.getTrip(), tripMember.getMember(), request.content()));
		publish(tripId, message);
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
	@Transactional(readOnly = true)
	public Message getMessage(Long messageId) {
		return messageRepository.findById(messageId)
			.orElseThrow(() -> new CustomException(ErrorCode.MESSAGE_NOT_FOUND));
	}

	/** 여행 참여에 "OO님이 참여했습니다." SYSTEM 메시지를 남긴다. 참여와 같은 트랜잭션에서 저장하고, 전송은 커밋 뒤에 한다 */
	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void createJoinMessage(TripMemberJoinedEvent event) {
		createMemberChangeSystemMessage(tripService.findTrip(event.tripId()), event.memberId(), "님이 참여했습니다.");
	}

	/**
	 * 나가기·강퇴에 "OO님이 나갔습니다." SYSTEM 메시지를 남긴다. 나가기·강퇴와 같은 트랜잭션에서 저장해 둘 중 하나만 반영되지 않게 하고,
	 * 전송은 다른 메시지처럼 커밋 뒤에 한다. 여행 삭제도 같은 이벤트를 발행하는데, 그때는 남길 여행방이 없으므로 건너뛴다
	 */
	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void createLeaveMessage(TripMemberLeftEvent event) {
		Trip trip;
		try {
			trip = tripService.findTrip(event.tripId());
		} catch (CustomException e) {
			if (e.getErrorCode() == ErrorCode.TRIP_NOT_FOUND) {
				return;
			}
			throw e;
		}
		createMemberChangeSystemMessage(trip, event.memberId(), "님이 나갔습니다.");
	}

	/**
	 * 투표를 만들면 투표 카드(VOTE) 메시지를 남긴다. 투표와 같은 트랜잭션에서 저장하고, 전송은 커밋 뒤에 한다.
	 * 투표 화면이 찬반 투표만 보여 주므로 다른 종류는 남기지 않는다
	 */
	@TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
	public void createVoteMessage(VoteCreatedEvent event) {
		if (event.voteType() != VoteType.PROS_CONS) {
			return;
		}
		TripMember tripMember = tripMemberService.getActiveTripMember(event.tripId(), event.memberId());
		Message message = messageRepository.save(
			Message.createVote(tripMember.getTrip(), tripMember.getMember(), event.title()));
		publish(event.tripId(), message);
	}

	/** 커밋된 메시지를 여행방 구독자에게 보낸다. 커밋 전에 보내면 롤백된 메시지가 나갈 수 있다 */
	@TransactionalEventListener
	public void sendMessage(MessageCreatedEvent event) {
		messagingTemplate.convertAndSend(TRIP_TOPIC_PREFIX + event.tripId() + MESSAGE_TOPIC_SUFFIX, event.message());
	}

	/** 멤버의 참여·나가기를 알리는 SYSTEM 메시지를 저장하고 전송용 이벤트를 발행한다. 문구는 닉네임 뒤에 suffix를 붙인다 */
	private void createMemberChangeSystemMessage(Trip trip, Long memberId, String suffix) {
		String nickname = memberService.getMember(memberId).getNickname();
		Message message = messageRepository.save(Message.createSystem(trip, nickname + suffix));
		publish(trip.getId(), message);
	}

	private void publish(Long tripId, Message message) {
		eventPublisher.publishEvent(new MessageCreatedEvent(tripId, GetMessageResponseDto.from(message)));
	}
}
