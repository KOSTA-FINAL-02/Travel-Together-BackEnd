package com.traveltogether.assistant.dto.response;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.course.enums.CourseSection;

/** AI 비서가 제안한 일정. 코스에는 아직 담기지 않았고, 앱에서 등록 버튼을 눌러야 담긴다 */
public record CoursePlanResponseDto(List<Day> days) {

	public record Day(@JsonProperty("course_id") Long courseId, Integer day, LocalDate date, List<Place> places) {
	}

	public record Place(@JsonProperty("place_id") Long placeId, @JsonProperty("place_name") String placeName,
		String address, CourseSection section, String reason) {
	}
}
