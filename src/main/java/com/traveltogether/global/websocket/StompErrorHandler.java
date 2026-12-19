package com.traveltogether.global.websocket;

import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;

/**
 * 인터셉터가 던진 CustomException을 ERROR 프레임의 message(ErrorCode 메시지)·code(ErrorCode 코드) 헤더로 내려준다.
 * 기본 처리기는 감싼 예외의 문구("Failed to send message to ...")를 그대로 보낸다
 */
public class StompErrorHandler extends StompSubProtocolErrorHandler {

	@Override
	public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> clientMessage, Throwable ex) {
		Throwable cause = ex;
		while (cause != null && !(cause instanceof CustomException)) {
			cause = cause.getCause();
		}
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
}
