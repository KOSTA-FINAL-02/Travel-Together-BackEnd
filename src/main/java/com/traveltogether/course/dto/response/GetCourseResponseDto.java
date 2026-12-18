package com.traveltogether.course.dto.response;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.course.entity.Course;
import com.traveltogether.course.entity.CoursePlace;

/**
 * 하루치 코스. 장소가 없는 일차도 places가 빈 배열로 나간다.
 */
public record GetCourseResponseDto(
	@JsonProperty("course_id") Long courseId,
	Integer day,
	LocalDate date,
	Long version,
	List<GetCoursePlaceResponseDto> places
) {

	/** 구간(아침·점심·저녁, enum 선언 순서) 다음 구간 안 순서로 정렬한다. DB의 section은 문자열이라 쿼리로는 이 순서를 낼 수 없다. */
	private static final Comparator<CoursePlace> PLACE_ORDER =
		Comparator.comparing(CoursePlace::getSection).thenComparing(CoursePlace::getPosition);

	/**
	 * 코스 장소·장소·카테고리를 fetch join으로 함께 조회한 Course를 넣는다. 그렇지 않으면 장소마다 쿼리가 더 나간다.
	 */
	public static GetCourseResponseDto from(Course course) {
		List<GetCoursePlaceResponseDto> places = course.getCoursePlaces().stream()
			.sorted(PLACE_ORDER)
			.map(GetCoursePlaceResponseDto::from)
			.toList();
		return new GetCourseResponseDto(
			course.getId(),
			course.getDay(),
			course.getDate(),
			course.getVersion(),
			places);
	}
}
