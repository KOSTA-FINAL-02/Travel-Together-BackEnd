package com.traveltogether.global.websocket;

import java.security.Principal;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.AbstractSubProtocolEvent;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

import lombok.extern.slf4j.Slf4j;

/**
 * 웹소켓 연결·구독·구독 해제·끊김 로그.
 * 구독·구독 해제 이벤트는 StompAuthChannelInterceptor를 통과한 프레임에만 발행되고, 연결 이벤트는 CONNECTED를 보낼 때 발행된다.
 * 거부된 프레임은 StompErrorHandler, 강퇴로 서버가 지운 구독은 StompAuthChannelInterceptor가 남긴다.
 */
@Slf4j
@Component
public class WebSocketEventLogger {

	@EventListener
	public void onConnected(SessionConnectedEvent event) {
		log.info("[WS] CONNECT session={} member={}", sessionId(event), memberId(event.getUser()));
	}

	@EventListener
	public void onSubscribe(SessionSubscribeEvent event) {
		StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
		log.info("[WS] SUBSCRIBE session={} member={} dest={} sub={}", accessor.getSessionId(),
			memberId(event.getUser()), accessor.getDestination(), accessor.getSubscriptionId());
	}

	@EventListener
	public void onUnsubscribe(SessionUnsubscribeEvent event) {
		StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
		log.info("[WS] UNSUBSCRIBE session={} member={} sub={}", accessor.getSessionId(), memberId(event.getUser()),
			accessor.getSubscriptionId());
	}

	@EventListener
	public void onDisconnect(SessionDisconnectEvent event) {
		log.info("[WS] DISCONNECT session={} member={} status={}", event.getSessionId(), memberId(event.getUser()),
			event.getCloseStatus().getCode());
	}

	private String sessionId(AbstractSubProtocolEvent event) {
		return StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
	}

	/** CONNECT에서 인증한 회원 id(principal 이름). 인증 전이면 - */
	private String memberId(Principal user) {
		return user == null ? "-" : user.getName();
	}
}
