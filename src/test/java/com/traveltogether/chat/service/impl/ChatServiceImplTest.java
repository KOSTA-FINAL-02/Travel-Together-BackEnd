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
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SubscriptionRegistry;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.DeleteSubscriptionsResponseDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.entity.Message;
import com.traveltogether.chat.enums.MessageType;
import com.traveltogether.chat.repository.MessageRepository;
import com.traveltogether.chat.service.impl.ChatServiceImpl.MessageCreatedEvent;
import com.traveltogether.chat.service.impl.ChatServiceImpl.SubscriptionsDeletedEvent;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;

/** 채팅 서비스 테스트. 저장소·여행 멤버 서비스·전송은 mock으로 대체한다 */
class ChatServiceImplTest {

	private final MessageRepository messageRepository = mock(MessageRepository.class);
	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
	private final SimpUserRegistry userRegistry = mock(SimpUserRegistry.class);
	private final MessageChannel brokerChannel = mock(MessageChannel.class);
	private final SimpleBrokerMessageHandler broker = mock(SimpleBrokerMessageHandler.class);
	private final SubscriptionRegistry subscriptionRegistry = mock(SubscriptionRegistry.class);
	private final ChatServiceImpl chatService = new ChatServiceImpl(messageRepository, tripMemberService,
		eventPublisher, messagingTemplate, userRegistry, brokerChannel, broker);

	private final Trip trip = Trip.builder().tripName("제주 여행").duration(2).invitationCode("CODE").build();
	private final Member member = Member.builder().email("jimin@test.com").nickname("지민").build();

	/** 멤버가 보낸 메시지를 TEXT로 저장하고, 바로 보내지 않고 커밋 뒤 전송용 이벤트만 발행한다 */
	@Test
	void createMessageTest() {
		when(tripMemberService.getActiveTripMember(1L, 2L)).thenReturn(TripMember.createGuest(trip, member));
		when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

		GetMessageResponseDto response = chatService.createMessage(2L, 1L, new CreateMessageRequestDto("안녕"));

		assertThat(response.messageType()).isEqualTo(MessageType.TEXT);
		assertThat(response.nickname()).isEqualTo("지민");
		assertThat(response.content()).isEqualTo("안녕");
		verify(eventPublisher).publishEvent(new MessageCreatedEvent(1L, response));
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

	/** SYSTEM 메시지는 보낸 회원 없이 저장하고 전송용 이벤트를 발행한다 */
	@Test
	void createSystemMessageTest() {
		when(messageRepository.save(any(Message.class))).thenAnswer(invocation -> invocation.getArgument(0));

		chatService.createSystemMessage(trip, "지민님이 들어왔습니다.");

		ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
		verify(messageRepository).save(saved.capture());
		assertThat(saved.getValue().getMessageType()).isEqualTo(MessageType.SYSTEM);
		assertThat(saved.getValue().getMember()).isNull();
		ArgumentCaptor<MessageCreatedEvent> event = ArgumentCaptor.forClass(MessageCreatedEvent.class);
		verify(eventPublisher).publishEvent(event.capture());
		assertThat(event.getValue().message().memberId()).isNull();
		assertThat(event.getValue().message().content()).isEqualTo("지민님이 들어왔습니다.");
	}

	/** 커밋 뒤 이벤트를 받으면 여행방 주소로 보낸다 */
	@Test
	void sendMessageTest() {
		GetMessageResponseDto message = GetMessageResponseDto.from(text("안녕"));

		chatService.sendMessage(new MessageCreatedEvent(1L, message));

		verify(messagingTemplate).convertAndSend("/topic/trips/1/messages", message);
	}

	/** 구독 해제는 바로 하지 않고 커밋 뒤 처리용 이벤트만 발행한다 */
	@Test
	void deleteSubscriptionsTest() {
		chatService.deleteSubscriptions(1L, 2L);

		verify(eventPublisher).publishEvent(new SubscriptionsDeletedEvent(1L, 2L));
		verifyNoInteractions(userRegistry, brokerChannel, broker);
	}

	/**
	 * 브로커 구독 목록에서 그 여행방 주소를 구독한 것 중 그 회원의 연결(session-1)만 UNSUBSCRIBE로 지우고,
	 * 본인에게 REMOVED_FROM_TRIP과 trip_id를 보낸다. 같은 방을 구독한 다른 회원의 연결(session-9)은 남긴다
	 */
	@Test
	void unsubscribeTest() {
		connected("session-1");
		MultiValueMap<String, String> found = new LinkedMultiValueMap<>();
		found.add("session-1", "sub-1");
		found.add("session-9", "sub-0");
		when(subscriptionRegistry.findSubscriptions(any())).thenReturn(found);

		chatService.unsubscribe(new SubscriptionsDeletedEvent(1L, 2L));

		ArgumentCaptor<org.springframework.messaging.Message<?>> lookup = ArgumentCaptor.forClass(
			org.springframework.messaging.Message.class);
		verify(subscriptionRegistry).findSubscriptions(lookup.capture());
		assertThat(SimpMessageHeaderAccessor.getDestination(lookup.getValue().getHeaders()))
			.isEqualTo("/topic/trips/1/messages");
		ArgumentCaptor<org.springframework.messaging.Message<?>> sent = ArgumentCaptor.forClass(
			org.springframework.messaging.Message.class);
		verify(brokerChannel).send(sent.capture());
		SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.wrap(sent.getValue());
		assertThat(accessor.getMessageType()).isEqualTo(SimpMessageType.UNSUBSCRIBE);
		assertThat(accessor.getSessionId()).isEqualTo("session-1");
		assertThat(accessor.getSubscriptionId()).isEqualTo("sub-1");
		ErrorCode errorCode = ErrorCode.REMOVED_FROM_TRIP;
		verify(messagingTemplate).convertAndSendToUser("2", "/queue/errors",
			new BaseResponseDto<>(errorCode.getCode(), errorCode.getMessage(), DeleteSubscriptionsResponseDto.of(1L)));
	}

	/**
	 * 리뷰 1번 상황: 구독이 브로커에는 등록됐지만 SimpUserRegistry에는 아직 기록되지 않았다(연결만 있음).
	 * 브로커 구독 목록에서 찾으므로 이 구독도 지운다
	 */
	@Test
	void unsubscribeBeforeUserRegistryTest() {
		SimpSession session = connected("session-1");
		MultiValueMap<String, String> found = new LinkedMultiValueMap<>();
		found.add("session-1", "sub-1");
		when(subscriptionRegistry.findSubscriptions(any())).thenReturn(found);

		chatService.unsubscribe(new SubscriptionsDeletedEvent(1L, 2L));

		assertThat(session.getSubscriptions()).isEmpty();
		ArgumentCaptor<org.springframework.messaging.Message<?>> sent = ArgumentCaptor.forClass(
			org.springframework.messaging.Message.class);
		verify(brokerChannel).send(sent.capture());
		assertThat(SimpMessageHeaderAccessor.wrap(sent.getValue()).getSubscriptionId()).isEqualTo("sub-1");
	}

	/** 연결 중이 아니면 아무것도 보내지 않는다 */
	@Test
	void unsubscribeNotConnectedTest() {
		when(userRegistry.getUser("2")).thenReturn(null);

		chatService.unsubscribe(new SubscriptionsDeletedEvent(1L, 2L));

		verifyNoInteractions(brokerChannel, messagingTemplate);
	}

	/** 회원 2가 연결 하나(sessionId)로 접속해 있고, SimpUserRegistry에는 그 연결의 구독 기록이 아직 없다 */
	private SimpSession connected(String sessionId) {
		SimpUser user = mock(SimpUser.class);
		SimpSession session = mock(SimpSession.class);
		when(userRegistry.getUser("2")).thenReturn(user);
		when(user.getName()).thenReturn("2");
		when(user.getSessions()).thenReturn(Set.of(session));
		when(session.getId()).thenReturn(sessionId);
		when(session.getSubscriptions()).thenReturn(Set.of());
		when(broker.getSubscriptionRegistry()).thenReturn(subscriptionRegistry);
		return session;
	}

	private Message text(String content) {
		return Message.createText(trip, member, content);
	}
}
