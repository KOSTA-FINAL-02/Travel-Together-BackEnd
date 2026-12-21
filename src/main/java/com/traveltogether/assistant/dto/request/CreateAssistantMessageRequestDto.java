package com.traveltogether.assistant.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAssistantMessageRequestDto(
	@NotBlank @Size(max = 1000) String content
) {
}
