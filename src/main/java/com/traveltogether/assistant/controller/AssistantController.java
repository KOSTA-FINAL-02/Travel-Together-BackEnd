package com.traveltogether.assistant.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.assistant.dto.request.CreateAssistantMessageRequestDto;
import com.traveltogether.assistant.dto.response.CreateAssistantMessageResponseDto;
import com.traveltogether.assistant.dto.response.GetAssistantMessageResponseDto;
import com.traveltogether.assistant.service.AssistantService;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}/assistant-messages")
public class AssistantController {

	private final AssistantService assistantService;

	/**
	 * AI 비서와의 지난 대화 조회
	 */
	@GetMapping
	public ResponseEntity<BaseResponseDto<List<GetAssistantMessageResponseDto>>> getAssistantMessages(
		@PathVariable("trip_id") Long tripId,
		@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(assistantService.getAssistantMessages(member.memberId(), tripId));
	}

	/**
	 * AI 비서에게 질문
	 */
	@PostMapping
	public ResponseEntity<BaseResponseDto<CreateAssistantMessageResponseDto>> createAssistantMessage(
		@PathVariable("trip_id") Long tripId,
		@AuthenticationPrincipal CustomMemberDetails member,
		@Valid @RequestBody CreateAssistantMessageRequestDto request) {

		return BaseResponseDto.ok(assistantService.createAssistantMessage(member.memberId(), tripId, request));
	}
}
