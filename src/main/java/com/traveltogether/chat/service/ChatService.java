package com.traveltogether.chat.service;

import java.util.List;

import com.traveltogether.chat.dto.request.CreateMessageRequestDto;
import com.traveltogether.chat.dto.response.GetMessageResponseDto;
import com.traveltogether.chat.entity.Message;

public interface ChatService {

	/**
	 * 텍스트 메시지 보내기. 저장하고 트랜잭션이 커밋되면 /topic/trips/{trip_id}/messages 구독자에게 보낸다.
	 * 여행의 현재 멤버가 아니면 FORBIDDEN
	 */
	void createMessage(Long memberId, Long tripId, CreateMessageRequestDto request);

	/**
	 * 이전 메시지 조회. beforeId가 없으면 가장 최근 size개, 있으면 그보다 오래된 size개를 오래된→최신 순으로 준다.
	 * size는 1~100(아니면 INVALID_INPUT), 여행의 현재 멤버가 아니면 FORBIDDEN
	 */
	List<GetMessageResponseDto> getMessages(Long memberId, Long tripId, Long beforeId, int size);

	/** id로 메시지를 조회한다. 없으면 MESSAGE_NOT_FOUND. 여행 멤버인지는 부르는 쪽이 확인한다 */
	Message getMessage(Long messageId);
}
