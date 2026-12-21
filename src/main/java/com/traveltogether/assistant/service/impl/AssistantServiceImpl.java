package com.traveltogether.assistant.service.impl;

import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.stereotype.Service;

import com.traveltogether.assistant.dto.request.CreateAssistantMessageRequestDto;
import com.traveltogether.assistant.dto.response.CreateAssistantMessageResponseDto;
import com.traveltogether.assistant.service.AssistantService;
import com.traveltogether.assistant.tool.AssistantToolContext;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AssistantServiceImpl implements AssistantService {

	private final ChatClient assistantChatClient;
	private final TripService tripService;

	// 모델 응답을 기다리는 동안 DB 연결을 잡지 않도록 트랜잭션을 걸지 않는다
	@Override
	public CreateAssistantMessageResponseDto createAssistantMessage(Long memberId, Long tripId,
		CreateAssistantMessageRequestDto request) {

		tripService.validateTripMember(memberId, tripId);

		String answer = assistantChatClient.prompt()
			.user(request.content())
			.advisors(advisor -> advisor.param(MemoryAdvisor.CONVERSATION_ID, tripId + ":" + memberId))
			.toolContext(Map.of(AssistantToolContext.MEMBER_ID, memberId, AssistantToolContext.TRIP_ID, tripId))
			.call()
			.content();

		return CreateAssistantMessageResponseDto.of(answer);
	}
}
