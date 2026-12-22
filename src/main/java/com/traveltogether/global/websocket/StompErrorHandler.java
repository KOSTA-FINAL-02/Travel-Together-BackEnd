package com.traveltogether.global.websocket;

import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;

import lombok.extern.slf4j.Slf4j;

/**
 * 인터셉터가 던진 CustomException을 ERROR 프레임의 message(ErrorCode 메시지)·code(ErrorCode 코드) 헤더로 내려준다.
 * 기본 처리기는 감싼 예외의 문구("Failed to send message to ...")를 그대로 보낸다
 * 거부된 프레임은 명령·주소·코드를 WARN 한 줄로 남긴다
 */
@Slf4j
public class StompErrorHandler extends StompSubProtocolErrorHandler {

	@Override
	public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> clientMessage, Throwable ex) {
		Throwable cause = ex;
		while (cause != null && !(cause instanceof CustomException)) {
			cause = cause.getCause();
		}
		String reason = cause instanceof CustomException found ? "code=" + found.getErrorCode().getCode()
			: ex.getClass().getSimpleName() + ": " + ex.getMessage();
		logRejected(clientMessage, reason);
		if (!(cause instanceof CustomException customException)) {
			return super.handleClientMessageProcessingError(clientMessage, ex);
		}
		ErrorCode errorCode = customException.getErrorCode();
		StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
		accessor.setMessage(errorCode.getMessage());
		accessor.setNativeHeader("code", String.valueOf(errorCode.getCode()));
		accessor.setLeaveMutable(true);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}

	/** 거부된 프레임의 명령·연결·주소와 이유. 프레임을 읽기 전에 실패하면 clientMessage가 없다 */
	private void logRejected(Message<byte[]> clientMessage, String reason) {
		if (clientMessage == null) {
			log.warn("[WS] REJECT {}", reason);
			return;
		}
		StompHeaderAccessor accessor = StompHeaderAccessor.wrap(clientMessage);
		log.warn("[WS] REJECT {} session={} dest={} {}", accessor.getCommand(), accessor.getSessionId(),
			accessor.getDestination(), reason);
	}
}
