package com.traveltogether.chat.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.service.ChatService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 여행방 채팅. 보내기는 STOMP, 이전 메시지 조회는 REST */
@Slf4j
@RestController
@RequiredArgsConstructor
public class ChatController {

	private final ChatService chatService;

	/**
	 * 메시지 보내기 (STOMP SEND /app/trips/{trip_id}/messages).
	 * 받는 쪽에는 /topic/trips/{trip_id}/messages로 전달된다. principal 이름은 CONNECT에서 인증한 회원 id다
	 */
	@MessageMapping("/trips/{trip_id}/messages")
	public void createMessage(@DestinationVariable("trip_id") Long tripId,
		@Valid @Payload CreateMessageRequestDto request, Principal principal) {
		chatService.createMessage(Long.valueOf(principal.getName()), tripId, request);
	}

	/**
	 * 이전 메시지 조회. 오래된→최신 순이고, 목록 첫 메시지의 id를 다음 before_id로 쓴다.
	 * 받은 개수가 size보다 적으면 더 오래된 메시지가 없다
	 */
	@GetMapping("/api/v1/trips/{trip_id}/messages")
	public ResponseEntity<BaseResponseDto<List<GetMessageResponseDto>>> getMessages(
		@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId,
		@RequestParam(value = "before_id", required = false) Long beforeId,
		@RequestParam(value = "size", defaultValue = "30") int size) {
		return BaseResponseDto.ok(chatService.getMessages(member.memberId(), tripId, beforeId, size));
	}

	/**
	 * 보내기 실패를 보낸 사람의 그 연결에만 /user/queue/chat-errors로 알린다. 형식은 REST 실패 응답과 같다.
	 * 다른 기능의 에러와 섞이지 않게 채팅 전용 큐를 쓴다. 강퇴 같은 공통 알림은 /user/queue/errors로 간다
	 */
	@MessageExceptionHandler
	@SendToUser(destinations = "/queue/chat-errors", broadcast = false)
	public BaseResponseDto<Void> handleMessageException(Exception e) {
		if (e instanceof CustomException customException) {
			return BaseResponseDto.error(customException.getErrorCode()).getBody();
		}
		if (e instanceof MethodArgumentNotValidException notValid && notValid.getBindingResult() != null) {
			FieldError fieldError = notValid.getBindingResult().getFieldError();
			String message = fieldError != null ? fieldError.getDefaultMessage() : ErrorCode.INVALID_INPUT.getMessage();
			return BaseResponseDto.error(ErrorCode.INVALID_INPUT, message).getBody();
		}
		if (e instanceof MessageConversionException) {
			return BaseResponseDto.error(ErrorCode.INVALID_INPUT).getBody();
		}
		log.error("채팅 메시지 처리 중 처리하지 못한 예외", e);
		return BaseResponseDto.error(ErrorCode.INTERNAL_SERVER_ERROR).getBody();
	}
}
