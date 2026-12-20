package com.traveltogether.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SubscriptionRegistry;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

/** 여행방 구독 정리 테스트. 회원 레지스트리·브로커·브로커 채널은 mock으로 대체한다 */
class TripSubscriptionManagerTest {

	private final SimpUserRegistry userRegistry = mock(SimpUserRegistry.class);
	private final MessageChannel brokerChannel = mock(MessageChannel.class);
	private final SimpleBrokerMessageHandler broker = mock(SimpleBrokerMessageHandler.class);
	private final SubscriptionRegistry subscriptionRegistry = mock(SubscriptionRegistry.class);
	private final TripSubscriptionManager manager = new TripSubscriptionManager(userRegistry, brokerChannel, broker);

	/**
	 * 브로커 구독 목록에서 그 여행방 주소를 구독한 것 중 그 회원의 연결(session-1)만 UNSUBSCRIBE로 지운다.
	 * 같은 방을 구독한 다른 회원의 연결(session-9)은 남긴다
	 */
	@Test
	void deleteSubscriptionsTest() {
		connected("session-1");
		MultiValueMap<String, String> found = new LinkedMultiValueMap<>();
		found.add("session-1", "sub-1");
		found.add("session-9", "sub-0");
		when(subscriptionRegistry.findSubscriptions(any())).thenReturn(found);

		manager.deleteSubscriptions(1L, 2L);

		ArgumentCaptor<Message<?>> lookup = ArgumentCaptor.forClass(Message.class);
		verify(subscriptionRegistry).findSubscriptions(lookup.capture());
		assertThat(SimpMessageHeaderAccessor.getDestination(lookup.getValue().getHeaders()))
			.isEqualTo("/topic/trips/1/messages");
		ArgumentCaptor<Message<?>> sent = ArgumentCaptor.forClass(Message.class);
		verify(brokerChannel).send(sent.capture());
		SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.wrap(sent.getValue());
		assertThat(accessor.getMessageType()).isEqualTo(SimpMessageType.UNSUBSCRIBE);
		assertThat(accessor.getSessionId()).isEqualTo("session-1");
		assertThat(accessor.getSubscriptionId()).isEqualTo("sub-1");
	}

	/**
	 * 구독이 브로커에는 등록됐지만 SimpUserRegistry에는 아직 기록되지 않았다(연결만 있음).
	 * 브로커 구독 목록에서 찾으므로 이 구독도 지운다
	 */
	@Test
	void deleteSubscriptionsBeforeUserRegistryTest() {
		SimpSession session = connected("session-1");
		MultiValueMap<String, String> found = new LinkedMultiValueMap<>();
		found.add("session-1", "sub-1");
		when(subscriptionRegistry.findSubscriptions(any())).thenReturn(found);

		manager.deleteSubscriptions(1L, 2L);

		assertThat(session.getSubscriptions()).isEmpty();
		ArgumentCaptor<Message<?>> sent = ArgumentCaptor.forClass(Message.class);
		verify(brokerChannel).send(sent.capture());
		assertThat(SimpMessageHeaderAccessor.wrap(sent.getValue()).getSubscriptionId()).isEqualTo("sub-1");
	}

	/** 연결 중이 아니면 브로커에 아무것도 보내지 않는다 */
	@Test
	void deleteSubscriptionsNotConnectedTest() {
		when(userRegistry.getUser("2")).thenReturn(null);

		manager.deleteSubscriptions(1L, 2L);

		verifyNoInteractions(brokerChannel, broker);
	}

	/** 회원 2가 연결 하나(sessionId)로 접속해 있고, SimpUserRegistry에는 그 연결의 구독 기록이 아직 없다 */
	private SimpSession connected(String sessionId) {
		SimpUser user = mock(SimpUser.class);
		SimpSession session = mock(SimpSession.class);
		when(userRegistry.getUser("2")).thenReturn(user);
		when(user.getSessions()).thenReturn(Set.of(session));
		when(session.getId()).thenReturn(sessionId);
		when(session.getSubscriptions()).thenReturn(Set.of());
		when(broker.getSubscriptionRegistry()).thenReturn(subscriptionRegistry);
		return session;
	}
}
