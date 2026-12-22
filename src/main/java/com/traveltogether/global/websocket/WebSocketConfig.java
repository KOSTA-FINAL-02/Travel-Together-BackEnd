package com.traveltogether.global.websocket;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import lombok.RequiredArgsConstructor;

/**
 * 웹소켓(STOMP) 설정. 실시간 기능을 쓰는 모든 도메인이 연결 하나를 함께 쓴다.
 * 연결은 /ws, 보내기는 /app/..., 받기는 /topic/..., 한 사람에게 보내는 공통 알림(강퇴 등)은 /user/queue/errors.
 * 보내기 실패는 기능마다 /user/queue/{기능}-errors로 나눠 보낸다.
 * 채팅: 보내기 /app/trips/{trip_id}/messages, 받기 /topic/trips/{trip_id}/messages, 보내기 실패 /user/queue/chat-errors
 * 코스: 받기 /topic/trips/{trip_id}/courses (장소 추가·삭제·옮기기는 REST로 보내고, 커밋된 변경을 여기로 받는다)
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

	private final StompAuthChannelInterceptor stompAuthChannelInterceptor;

	/** 앱(React Native)은 순수 WebSocket을 쓰므로 SockJS는 켜지 않는다. 쿠키가 아닌 JWT로 인증하므로 Origin은 모두 허용한다 */
	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws").setAllowedOriginPatterns("*");
		registry.setErrorHandler(new StompErrorHandler());
	}

	/** 서버 메모리 브로커. /topic은 여러 사람(여행방), /queue는 한 사람에게 보내는 메시지에 쓴다 */
	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.enableSimpleBroker("/topic", "/queue");
		registry.setApplicationDestinationPrefixes("/app");
	}

	/** 클라이언트가 보내는 모든 프레임을 인증·인가 인터셉터에 먼저 통과시킨다 */
	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(stompAuthChannelInterceptor);
	}
}
