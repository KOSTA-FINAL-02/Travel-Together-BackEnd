package com.traveltogether.assistant.service.impl;

import java.time.Instant;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.session.SessionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.assistant.dto.request.CreateAssistantMessageRequestDto;
import com.traveltogether.assistant.dto.response.CreateAssistantMessageResponseDto;
import com.traveltogether.assistant.service.AssistantService;
import com.traveltogether.assistant.tool.AssistantToolContext;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.trip.service.TripService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AssistantServiceImpl implements AssistantService {

	private final ChatClient assistantChatClient;
	private final TripService tripService;
	private final SessionService sessionService;

	// 모델 응답을 기다리는 동안 DB 연결을 잡지 않도록 트랜잭션을 걸지 않는다
	@Override
	public CreateAssistantMessageResponseDto createAssistantMessage(Long memberId, Long tripId,
		CreateAssistantMessageRequestDto request) {

		tripService.validateTripMember(memberId, tripId);

		String answer;
		try {
			answer = assistantChatClient.prompt()
				.user(request.content())
				.advisors(advisor -> advisor.param(MemoryAdvisor.CONVERSATION_ID, sessionId(memberId, tripId)))
				.toolContext(Map.of(AssistantToolContext.MEMBER_ID, memberId, AssistantToolContext.TRIP_ID, tripId))
				.call()
				.content();
		} finally {
			deleteIfLeft(memberId, tripId);
		}

		return CreateAssistantMessageResponseDto.of(answer);
	}

	@Override
	@Transactional
	public void deleteAssistantMessages(Long memberId, Long tripId) {
		sessionService.delete(sessionId(memberId, tripId));
	}

	@Override
	@Transactional
	public int deleteExpiredAssistantMessages() {
		return sessionService.deleteExpiredSessions(Instant.now());
	}

	// 모델 응답을 기다리는 사이에 탈퇴·강퇴됐으면, 삭제 뒤에 다시 저장된 대화를 지우고 거부한다
	private void deleteIfLeft(Long memberId, Long tripId) {
		try {
			tripService.validateTripMember(memberId, tripId);
		} catch (CustomException e) {
			sessionService.delete(sessionId(memberId, tripId));
			throw e;
		}
	}

	private String sessionId(Long memberId, Long tripId) {
		return tripId + ":" + memberId;
	}
}
