package com.traveltogether.course.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.course.entity.CoursePlace;
import com.traveltogether.course.enums.CourseSection;

/**
 * 일차에 담긴 장소 줄 하나
 */
public record GetCoursePlaceResponseDto(
	@JsonProperty("course_place_id") Long coursePlaceId,
	CourseSection section,
	Integer position,
	String description,
	GetCoursePlaceInfoResponseDto place
) {

	public static GetCoursePlaceResponseDto from(CoursePlace coursePlace) {
		return new GetCoursePlaceResponseDto(
			coursePlace.getId(),
			coursePlace.getSection(),
			coursePlace.getPosition(),
			coursePlace.getDescription(),
			GetCoursePlaceInfoResponseDto.from(coursePlace.getPlace()));
	}
}
