package com.traveltogether.assistant.dto.response;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 저장된 대화 한 줄. coursePlan과 recommendedPlaces는 일정을 제안하거나 장소를 추천한 답에만 있다 */
public record GetAssistantMessageResponseDto(
	@JsonProperty("message_id") String messageId,
	@JsonProperty("is_mine") boolean isMine,
	String content,
	@JsonProperty("created_at") Instant createdAt,
	@JsonProperty("course_plan") CoursePlanResponseDto coursePlan,
	@JsonProperty("recommended_places") List<RecommendedPlaceResponseDto> recommendedPlaces
) {
}
