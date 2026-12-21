package com.traveltogether.assistant.service;

import com.traveltogether.assistant.dto.request.CreateAssistantMessageRequestDto;
import com.traveltogether.assistant.dto.response.CreateAssistantMessageResponseDto;

public interface AssistantService {

	/**
	 * AI 비서에게 질문하고 답을 받는다. 대화는 여행·회원별로 이어진다
	 */
	CreateAssistantMessageResponseDto createAssistantMessage(Long memberId, Long tripId,
		CreateAssistantMessageRequestDto request);

	/**
	 * 여행에서 나간 회원의 비서 대화를 지운다
	 */
	void deleteAssistantMessages(Long memberId, Long tripId);

	/**
	 * 보존 기한이 지난 비서 대화를 지우고 지운 세션 수를 돌려준다
	 */
	int deleteExpiredAssistantMessages();
}
