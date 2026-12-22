package com.traveltogether.global.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;

import com.traveltogether.global.exception.ErrorCode;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 구독 거절 알림 테스트. 연결 출력 채널은 mock으로 대체한다 */
class SubscriptionRejectNotifierTest {

	private final MessageChannel clientOutboundChannel = mock(MessageChannel.class);
	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private final SubscriptionRejectNotifier notifier = new SubscriptionRejectNotifier(clientOutboundChannel, jsonMapper);

	/** 알림 큐를 구독한 연결이면, 그 구독 id로 MESSAGE 프레임({ code, message, data: { trip_id, destination } })을 보낸다 */
	@Test
	void notifyRejectedTest() {
		notifier.addNoticeSubscription("sess-1", "sub-0");

		boolean notified = notifier.notifyRejected("sess-1", ErrorCode.FORBIDDEN, 5L, "/topic/trips/5/courses");

		assertThat(notified).isTrue();
		ArgumentCaptor<Message<?>> sent = ArgumentCaptor.forClass(Message.class);
		verify(clientOutboundChannel).send(sent.capture());
		SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.wrap(sent.getValue());
		assertThat(headers.getMessageType()).isEqualTo(SimpMessageType.MESSAGE);
		assertThat(headers.getSessionId()).isEqualTo("sess-1");
		assertThat(headers.getSubscriptionId()).isEqualTo("sub-0");
		assertThat(headers.getDestination()).isEqualTo("/user/queue/errors");
		JsonNode body = jsonMapper.readTree(new String((byte[])sent.getValue().getPayload(), StandardCharsets.UTF_8));
		assertThat(body.get("code").asInt()).isEqualTo(40300);
		assertThat(body.get("data").get("trip_id").asLong()).isEqualTo(5L);
		assertThat(body.get("data").get("destination").asString()).isEqualTo("/topic/trips/5/courses");
	}

	/** 알림 큐를 구독하지 않았거나, 해제했거나, 연결이 끊긴 연결이면 보내지 않고 false를 돌려준다 */
	@Test
	void notifyRejectedWithoutNoticeQueueTest() {
		assertThat(notifier.notifyRejected("sess-1", ErrorCode.FORBIDDEN, 5L, "/topic/trips/5/courses")).isFalse();

		notifier.addNoticeSubscription("sess-2", "sub-0");
		notifier.removeSubscription("sess-2", "sub-0");
		assertThat(notifier.notifyRejected("sess-2", ErrorCode.FORBIDDEN, 5L, "/topic/trips/5/courses")).isFalse();

		notifier.addNoticeSubscription("sess-3", "sub-0");
		notifier.removeSession("sess-3");
		assertThat(notifier.notifyRejected("sess-3", ErrorCode.FORBIDDEN, 5L, "/topic/trips/5/courses")).isFalse();

		verifyNoInteractions(clientOutboundChannel);
	}

	/** 다른 구독을 해제해도 알림 큐 구독 기록은 남는다 */
	@Test
	void removeOtherSubscriptionTest() {
		notifier.addNoticeSubscription("sess-1", "sub-0");
		notifier.removeSubscription("sess-1", "sub-7");

		assertThat(notifier.notifyRejected("sess-1", ErrorCode.FORBIDDEN, null, "/topic/trips/**")).isTrue();
	}

	/**
	 * 알림 큐는 연결마다 하나만 기록한다. 두 번째는 기록하지 않고 false(인터셉터가 그 신청을 거절).
	 * 기존 구독은 그대로라 거절 알림은 첫 구독으로 간다. 다른 구독 id를 해제해도 기록은 남고, 기존 구독을 해제하면 다시 기록할 수 있다
	 */
	@Test
	void addSecondNoticeSubscriptionTest() {
		assertThat(notifier.addNoticeSubscription("sess-1", "sub-A")).isTrue();
		assertThat(notifier.addNoticeSubscription("sess-1", "sub-B")).isFalse();

		notifier.removeSubscription("sess-1", "sub-B");
		assertThat(notifier.notifyRejected("sess-1", ErrorCode.FORBIDDEN, null, "/user/queue/errors")).isTrue();
		ArgumentCaptor<Message<?>> sent = ArgumentCaptor.forClass(Message.class);
		verify(clientOutboundChannel).send(sent.capture());
		assertThat(SimpMessageHeaderAccessor.wrap(sent.getValue()).getSubscriptionId()).isEqualTo("sub-A");

		notifier.removeSubscription("sess-1", "sub-A");
		assertThat(notifier.addNoticeSubscription("sess-1", "sub-B")).isTrue();
	}
}
