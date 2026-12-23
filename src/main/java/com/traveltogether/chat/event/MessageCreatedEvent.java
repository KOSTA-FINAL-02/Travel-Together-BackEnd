package com.traveltogether.chat.event;

import com.traveltogether.chat.dto.response.GetMessageResponseDto;

/** 저장한 메시지를 커밋 뒤에 보내려고 발행하는 이벤트. 여행방 구독자 전송과 푸시가 받는다 */
public record MessageCreatedEvent(Long tripId, GetMessageResponseDto message) {
}
