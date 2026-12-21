package com.traveltogether.assistant.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

/** coursePlan은 이번 답에서 일정을 제안했을 때만 있다 */
public record CreateAssistantMessageResponseDto(String content,
	@JsonProperty("course_plan") CoursePlanResponseDto coursePlan) {

	public static CreateAssistantMessageResponseDto of(String content, CoursePlanResponseDto coursePlan) {
		return new CreateAssistantMessageResponseDto(content, coursePlan);
	}
}
