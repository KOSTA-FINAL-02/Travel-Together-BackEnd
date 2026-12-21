package com.traveltogether.assistant.dto.response;

public record CreateAssistantMessageResponseDto(String content) {

	public static CreateAssistantMessageResponseDto of(String content) {
		return new CreateAssistantMessageResponseDto(content);
	}
}
