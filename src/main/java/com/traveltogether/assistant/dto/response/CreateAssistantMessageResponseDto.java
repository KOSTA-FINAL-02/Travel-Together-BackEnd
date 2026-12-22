package com.traveltogether.assistant.dto.response;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/** coursePlan과 recommendedPlaces는 이번 답에서 일정을 제안하거나 장소를 추천했을 때만 있다 */
public record CreateAssistantMessageResponseDto(String content,
	@JsonProperty("course_plan") CoursePlanResponseDto coursePlan,
	@JsonProperty("recommended_places") List<RecommendedPlaceResponseDto> recommendedPlaces) {

	public static CreateAssistantMessageResponseDto of(String content, CoursePlanResponseDto coursePlan,
		List<RecommendedPlaceResponseDto> recommendedPlaces) {
		return new CreateAssistantMessageResponseDto(content, coursePlan, recommendedPlaces);
	}
}
