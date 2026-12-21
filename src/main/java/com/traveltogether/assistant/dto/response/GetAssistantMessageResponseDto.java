package com.traveltogether.assistant.dto.response;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 저장된 대화 한 줄. coursePlan은 일정을 제안한 답에만 있다 */
public record GetAssistantMessageResponseDto(
	@JsonProperty("message_id") String messageId,
	@JsonProperty("is_mine") boolean isMine,
	String content,
	@JsonProperty("created_at") Instant createdAt,
	@JsonProperty("course_plan") CoursePlanResponseDto coursePlan
) {
}
