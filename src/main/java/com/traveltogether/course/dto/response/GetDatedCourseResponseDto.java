package com.traveltogether.course.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.course.entity.Course;

/** 날짜로 찾은 일차와 그 여행 */
public record GetDatedCourseResponseDto(@JsonProperty("trip_id") Long tripId, GetCourseResponseDto course) {

	public static GetDatedCourseResponseDto from(Course course) {
		return new GetDatedCourseResponseDto(course.getTrip().getId(), GetCourseResponseDto.from(course));
	}
}
