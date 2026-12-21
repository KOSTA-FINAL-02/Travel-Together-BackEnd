package com.traveltogether.assistant.service;

import com.traveltogether.assistant.dto.request.CreateAssistantMessageRequestDto;
import com.traveltogether.assistant.dto.response.CreateAssistantMessageResponseDto;

public interface AssistantService {

	/**
	 * AI 비서에게 질문하고 답을 받는다. 대화는 여행·회원별로 이어진다
	 */
	CreateAssistantMessageResponseDto createAssistantMessage(Long memberId, Long tripId,
		CreateAssistantMessageRequestDto request);
}
