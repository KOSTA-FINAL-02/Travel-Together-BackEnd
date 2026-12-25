package com.traveltogether.chat.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.test.util.ReflectionTestUtils;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.entity.Message;
import com.traveltogether.chat.enums.MessageType;
import com.traveltogether.chat.event.MessageCreatedEvent;
import com.traveltogether.chat.repository.MessageRepository;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.event.TripMemberJoinedEvent;
import com.traveltogether.trip.event.TripMemberLeftEvent;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;
import com.traveltogether.vote.enums.VoteType;
import com.traveltogether.vote.event.VoteCreatedEvent;

/** 채팅 서비스 테스트. 저장소·여행·회원 서비스·전송은 mock으로 대체한다 */
class ChatServiceImplTest {

	private final MessageRepository messageRepository = mock(MessageRepository.class);
	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final TripService tripService = mock(TripService.class);
	private final MemberService memberService = mock(MemberService.class);
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
	private final ChatServiceImpl chatService = new ChatServiceImpl(messageRepository, tripMemberService,
		tripService, memberService, eventPublisher, messagingTemplate);

	private final Trip trip = Trip.builder().tripName("제주 여행").duration(2).invitationCode("CODE").build();
	private final Member member = Member.builder().email("jimin@test.com").nickname("지민").build();

	/** 멤버가 보낸 메시지를 TEXT로 저장하고, 바로 보내지 않고 커밋 뒤 전송용 이벤트만 발행한다 */
	@Test
	void createMessageTest() {
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenReturn(TripMember.createGuest(trip, member));
		when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

		chatService.createMessage(2L, 1L, new CreateMessageRequestDto("안녕"));

		ArgumentCaptor<MessageCreatedEvent> event = ArgumentCaptor.forClass(MessageCreatedEvent.class);
		verify(eventPublisher).publishEvent(event.capture());
		assertThat(event.getValue().tripId()).isEqualTo(1L);
		assertThat(event.getValue().message().messageType()).isEqualTo(MessageType.TEXT);
		assertThat(event.getValue().message().nickname()).isEqualTo("지민");
		assertThat(event.getValue().message().content()).isEqualTo("안녕");
		verifyNoInteractions(messagingTemplate);
	}

	/** 여행 멤버가 아니면 FORBIDDEN이고 저장하지 않는다 */
	@Test
	void createMessageNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 3L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> chatService.createMessage(3L, 1L, new CreateMessageRequestDto("안녕")))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verify(messageRepository, never()).save(any());
	}

	/** 최근 것부터 잘라 온 메시지를 오래된→최신 순으로 돌려준다. before_id가 있으면 그 이전만 조회한다 */
	@Test
	void getMessagesTest() {
		when(messageRepository.findByTripIdOrderByIdDesc(1L, Limit.of(3)))
			.thenReturn(List.of(text("셋"), text("둘"), text("하나")));
		when(messageRepository.findByTripIdAndIdLessThanOrderByIdDesc(1L, 10L, Limit.of(2)))
			.thenReturn(List.of(text("넷"), text("다섯")));

		assertThat(chatService.getMessages(2L, 1L, null, 3))
			.extracting(GetMessageResponseDto::content).containsExactly("하나", "둘", "셋");
		assertThat(chatService.getMessages(2L, 1L, 10L, 2))
			.extracting(GetMessageResponseDto::content).containsExactly("다섯", "넷");
	}

	/** size가 1~100을 벗어나면 INVALID_INPUT이고 조회하지 않는다 */
	@Test
	void getMessagesSizeTest() {
		for (int size : new int[] {0, 101}) {
			assertThatThrownBy(() -> chatService.getMessages(2L, 1L, null, size))
				.isInstanceOfSatisfying(CustomException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		}
		verifyNoInteractions(messageRepository, tripMemberService);
	}

	/** 여행 멤버가 아니면 조회도 FORBIDDEN이다 */
	@Test
	void getMessagesNotMemberTest() {
		when(tripMemberService.getActiveTripMember(1L, 3L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> chatService.getMessages(3L, 1L, null, 30))
			.isInstanceOfSatisfying(CustomException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		verifyNoInteractions(messageRepository);
	}

	/** 참여하면 "OO님이 참여했습니다." SYSTEM 메시지를 보낸 회원 없이 저장하고, 바로 보내지 않고 전송용 이벤트만 발행한다 */
	@Test
	void createJoinMessageTest() {
		ReflectionTestUtils.setField(trip, "id", 1L);
		when(tripService.findTrip(1L)).thenReturn(trip);
		when(memberService.getMember(2L)).thenReturn(member);
		when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

		chatService.createJoinMessage(new TripMemberJoinedEvent(1L, 2L));

		ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
		verify(messageRepository).save(saved.capture());
		assertThat(saved.getValue().getMessageType()).isEqualTo(MessageType.SYSTEM);
		assertThat(saved.getValue().getMember()).isNull();
		ArgumentCaptor<MessageCreatedEvent> event = ArgumentCaptor.forClass(MessageCreatedEvent.class);
		verify(eventPublisher).publishEvent(event.capture());
		assertThat(event.getValue().tripId()).isEqualTo(1L);
		assertThat(event.getValue().message().content()).isEqualTo("지민님이 참여했습니다.");
		verifyNoInteractions(messagingTemplate);
	}

	/** 나가기·강퇴되면 "OO님이 나갔습니다." SYSTEM 메시지를 보낸 회원 없이 저장하고, 바로 보내지 않고 전송용 이벤트만 발행한다 */
	@Test
	void createLeaveMessageTest() {
		ReflectionTestUtils.setField(trip, "id", 1L);
		when(tripService.findTrip(1L)).thenReturn(trip);
		when(memberService.getMember(2L)).thenReturn(member);
		when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

		chatService.createLeaveMessage(new TripMemberLeftEvent(1L, 2L));

		ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
		verify(messageRepository).save(saved.capture());
		assertThat(saved.getValue().getMessageType()).isEqualTo(MessageType.SYSTEM);
		assertThat(saved.getValue().getMember()).isNull();
		ArgumentCaptor<MessageCreatedEvent> event = ArgumentCaptor.forClass(MessageCreatedEvent.class);
		verify(eventPublisher).publishEvent(event.capture());
		assertThat(event.getValue().tripId()).isEqualTo(1L);
		assertThat(event.getValue().message().memberId()).isNull();
		assertThat(event.getValue().message().content()).isEqualTo("지민님이 나갔습니다.");
		verifyNoInteractions(messagingTemplate);
	}

	/** 여행 삭제로 나간 것이면 메시지를 남길 여행이 없으므로 저장도 전송도 하지 않는다 */
	@Test
	void createLeaveMessageDeletedTripTest() {
		when(tripService.findTrip(1L)).thenThrow(new CustomException(ErrorCode.TRIP_NOT_FOUND));

		chatService.createLeaveMessage(new TripMemberLeftEvent(1L, 2L));

		verifyNoInteractions(messageRepository, eventPublisher);
	}

	/** 찬반 투표를 만들면 제목만 담은 VOTE 메시지를 만든 사람 이름으로 저장하고, 전송용 이벤트만 발행한다 */
	@Test
	void createVoteMessageTest() {
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenReturn(TripMember.createGuest(trip, member));
		when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

		chatService.createVoteMessage(new VoteCreatedEvent(1L, 10L, 2L, "지민", "여기 갈까?", VoteType.PROS_CONS));

		ArgumentCaptor<MessageCreatedEvent> event = ArgumentCaptor.forClass(MessageCreatedEvent.class);
		verify(eventPublisher).publishEvent(event.capture());
		assertThat(event.getValue().tripId()).isEqualTo(1L);
		assertThat(event.getValue().message().messageType()).isEqualTo(MessageType.VOTE);
		assertThat(event.getValue().message().nickname()).isEqualTo("지민");
		assertThat(event.getValue().message().content()).isEqualTo("여기 갈까?");
		verifyNoInteractions(messagingTemplate);
	}

	/** 투표 화면에 나오지 않는 장소·자유 투표는 메시지를 남기지 않는다 */
	@Test
	void createVoteMessageOtherTypeTest() {
		chatService.createVoteMessage(new VoteCreatedEvent(1L, 10L, 2L, "지민", "어디 갈까?", VoteType.PLACE));
		chatService.createVoteMessage(new VoteCreatedEvent(1L, 11L, 2L, "지민", "뭐 먹을까?", VoteType.FREE));

		verifyNoInteractions(messageRepository, eventPublisher);
	}

	/** 커밋 뒤 이벤트를 받으면 여행방 주소로 보낸다 */
	@Test
	void sendMessageTest() {
		GetMessageResponseDto message = GetMessageResponseDto.from(text("안녕"));

		chatService.sendMessage(new MessageCreatedEvent(1L, message));

		verify(messagingTemplate).convertAndSend("/topic/trips/1/messages", message);
	}

	private Message text(String content) {
		return Message.createText(trip, member, content);
	}
}
