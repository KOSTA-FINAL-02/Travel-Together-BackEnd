package com.traveltogether.course.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.course.enums.CourseSection;

import jakarta.validation.constraints.NotNull;

/**
 * 코스 장소 옮기기 요청. 같은 일차 안에서 구간과 구간 안 순서를 바꾼다.
 * position은 그 구간 안의 순번(1부터)이고, 범위를 넘으면 서버가 맨 앞이나 맨 끝으로 맞춘다.
 * 메모(description)는 이 요청으로 바꾸지 않는다.
 */
public record UpdateCoursePlaceRequestDto(
	@JsonProperty("section") @NotNull CourseSection section,
	@JsonProperty("position") @NotNull Integer position
) {
}
