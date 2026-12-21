package com.traveltogether.global.websocket;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.websocket.dto.response.RejectSubscriptionResponseDto;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * 거절된 구독을 그 연결의 공통 알림 구독(/user/queue/errors)으로 바로 알린다.
 * 브로커를 거치지 않고 연결로 직접 MESSAGE 프레임을 보내므로, 알림 큐 구독이 브로커에 아직 등록되기 전이어도
 * 앱이 그 구독을 보낸 뒤라면 받는다(STOMP 클라이언트는 구독을 보낸 순간 그 구독 id로 받을 준비를 한다).
 * 연결마다 알림 큐의 구독 id를 하나 기억한다(알림 큐는 연결마다 하나만 허용). 구독 신청이 받은 순서대로 들어오는 preSend에서 기록하므로,
 * 앱이 알림 큐를 먼저 구독하면 그 뒤의 거절은 항상 알릴 곳이 있다.
 */
@Slf4j
@Component
public class SubscriptionRejectNotifier {

	/** 앱이 구독하는 공통 알림 큐 주소. 알림 MESSAGE 프레임의 destination으로도 쓴다 */
	static final String NOTICE_QUEUE = "/user/queue/errors";

	private final MessageChannel clientOutboundChannel;
	private final JsonMapper jsonMapper;
	/** 연결 id → 그 연결의 알림 큐 구독 id */
	private final Map<String, String> noticeSubscriptions = new ConcurrentHashMap<>();

	public SubscriptionRejectNotifier(@Qualifier("clientOutboundChannel") MessageChannel clientOutboundChannel,
		JsonMapper jsonMapper) {
		this.clientOutboundChannel = clientOutboundChannel;
		this.jsonMapper = jsonMapper;
	}

	/**
	 * 그 연결의 알림 큐 구독을 기록한다. 알림 큐는 연결마다 하나만 둔다.
	 * 이미 기록된 구독이 있으면 기록하지 않고 false를 돌려준다(인터셉터가 그 두 번째 신청을 거절한다).
	 * 확인과 기록을 한 번에(putIfAbsent) 해서 같은 연결의 신청이 겹쳐도 하나만 기록된다
	 *
	 * @return 기록했으면 true, 이미 알림 큐 구독이 있으면 false
	 */
	public boolean addNoticeSubscription(String sessionId, String subscriptionId) {
		if (sessionId == null || subscriptionId == null) {
			return false;
		}
		return noticeSubscriptions.putIfAbsent(sessionId, subscriptionId) == null;
	}

	/** 그 연결이 구독 하나를 해제했다. 알림 큐 구독이면 잊는다 */
	public void removeSubscription(String sessionId, String subscriptionId) {
		if (sessionId != null && subscriptionId != null) {
			noticeSubscriptions.remove(sessionId, subscriptionId);
		}
	}

	/** 연결이 끊겼다 */
	public void removeSession(String sessionId) {
		if (sessionId != null) {
			noticeSubscriptions.remove(sessionId);
		}
	}

	/**
	 * 거절된 구독을 그 연결의 알림 큐 구독으로 알린다. 형식은 { code, message, data: { trip_id, destination } }.
	 *
	 * @return 알릴 곳(알림 큐 구독)이 없으면 false. 호출한 쪽은 다른 방법(ERROR 프레임)으로 알려야 한다
	 */
	public boolean notifyRejected(String sessionId, ErrorCode errorCode, Long tripId, String destination) {
		String subscriptionId = sessionId == null ? null : noticeSubscriptions.get(sessionId);
		if (subscriptionId == null) {
			return false;
		}
		BaseResponseDto<RejectSubscriptionResponseDto> body = new BaseResponseDto<>(errorCode.getCode(),
			errorCode.getMessage(), RejectSubscriptionResponseDto.of(tripId, destination));
		SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
		headers.setSessionId(sessionId);
		headers.setSubscriptionId(subscriptionId);
		headers.setDestination(NOTICE_QUEUE);
		headers.setContentType(MimeTypeUtils.APPLICATION_JSON);
		headers.setLeaveMutable(true);
		clientOutboundChannel.send(MessageBuilder.createMessage(jsonMapper.writeValueAsBytes(body),
			headers.getMessageHeaders()));
		return true;
	}
}
