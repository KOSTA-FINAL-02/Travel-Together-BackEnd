package com.traveltogether.global.websocket;

import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.AbstractBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SubscriptionRegistry;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 여행방 구독 정리. 나가거나 강퇴된 회원의 구독을 서버가 브로커에서 지운다.
 * 클라이언트가 보내는 UNSUBSCRIBE와 같은 메시지를 서버가 만들어 브로커에 넣는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TripSubscriptionManager {

	private static final String TRIP_TOPIC_PREFIX = "/topic/trips/";
	/** 나가기·강퇴 때 구독을 지울 여행방 주소의 끝부분(채팅·코스·북마크). 다른 도메인의 실시간 주소가 생기면 더한다 */
	private static final List<String> TRIP_TOPIC_SUFFIXES = List.of("/messages", "/courses", "/bookmarks");

	/** 연결 중인 회원과 세션 목록. 회원 이름은 회원 id다 */
	private final SimpUserRegistry userRegistry;
	/** 브로커로 바로 가는 채널. 필드 이름으로 WebSocket 설정의 brokerChannel 빈을 주입받는다 */
	private final MessageChannel brokerChannel;
	/** 메모리 브로커. 실제 배달 기준인 구독 목록을 조회한다. 필드 이름으로 simpleBrokerMessageHandler 빈을 주입받는다 */
	private final AbstractBrokerMessageHandler simpleBrokerMessageHandler;

	/** 브로커에서 지울 구독 하나. 브로커는 연결 id와 구독 id로 구독을 구분한다. destination은 로그용이다 */
	private record BrokerSubscription(String sessionId, String subscriptionId, String destination) {
	}

	/**
	 * 그 회원 모든 연결의 여행방 구독을 브로커에서 지운다. 연결 중이 아니면 아무 일도 하지 않는다.
	 * 연결은 CONNECT 때 SimpUserRegistry에 기록되지만, 구독은 브로커 등록보다 늦게 기록될 수 있다.
	 * 그래서 회원의 연결 id만 SimpUserRegistry에서 가져오고, 구독은 실제 배달 기준인 브로커 구독 목록에서 찾는다.
	 */
	public void deleteSubscriptions(Long tripId, Long memberId) {
		SimpUser user = userRegistry.getUser(String.valueOf(memberId));
		if (user == null) {
			return;
		}
		Set<String> sessionIds = user.getSessions().stream().map(SimpSession::getId).collect(Collectors.toSet());
		// 해제하면 브로커 구독 목록이 바로 바뀌므로, 지울 구독(연결 id, 구독 id)을 먼저 모아 둔다.
		List<BrokerSubscription> targets = new ArrayList<>();
		for (String suffix : TRIP_TOPIC_SUFFIXES) {
			String destination = TRIP_TOPIC_PREFIX + tripId + suffix;
			subscriptionRegistry().findSubscriptions(destinationMessage(destination))
				.forEach((sessionId, subscriptionIds) -> {
					if (sessionIds.contains(sessionId)) {
						subscriptionIds.forEach(id -> targets.add(new BrokerSubscription(sessionId, id, destination)));
					}
				});
		}
		for (BrokerSubscription target : targets) {
			log.info("[WS] FORCED UNSUBSCRIBE session={} member={} sub={} dest={} reason=LEFT_TRIP",
				target.sessionId(), memberId, target.subscriptionId(), target.destination());
			brokerChannel.send(unsubscribeMessage(target.sessionId(), target.subscriptionId(), null));
		}
	}

	/**
	 * 클라이언트가 보내는 UNSUBSCRIBE와 같은 메시지. 같은 연결·구독 id로 브로커에서 그 구독을 지운다.
	 * user는 없으면 null. 인터셉터는 웹소켓 설정이 만들어질 때 필요해서 이 빈을 주입받을 수 없으므로 static으로 둔다
	 */
	public static Message<byte[]> unsubscribeMessage(String sessionId, String subscriptionId, Principal user) {
		SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.UNSUBSCRIBE);
		accessor.setSessionId(sessionId);
		accessor.setSubscriptionId(subscriptionId);
		accessor.setUser(user);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}

	private SubscriptionRegistry subscriptionRegistry() {
		if (!(simpleBrokerMessageHandler instanceof SimpleBrokerMessageHandler simpleBroker)) {
			throw new IllegalStateException("메모리 브로커(enableSimpleBroker)에서만 구독 목록을 조회할 수 있습니다.");
		}
		return simpleBroker.getSubscriptionRegistry();
	}

	/** 브로커 구독 목록 조회용 메시지. 조회는 MESSAGE 타입과 주소만 본다 */
	private Message<byte[]> destinationMessage(String destination) {
		SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
		accessor.setDestination(destination);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}
}
