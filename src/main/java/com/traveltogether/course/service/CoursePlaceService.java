package com.traveltogether.course.service;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.entity.CoursePlace;

/** 코스에 담긴 장소 기능 */
public interface CoursePlaceService {

	/**
	 * 여행에 속한 코스 장소 조회 - expense 도메인의 지출 등록·수정에서 호출
	 */
	CoursePlace getCoursePlace(Long tripId, Long coursePlaceId);

	/**
	 * 일차에 장소 추가 - 북마크 줄·일정 추가 화면·장소 상세에서 호출. 담은 장소는 북마크에도 추가한다
	 */
	GetCourseResponseDto createCoursePlaces(Long tripId, Long courseId, Long memberId,
		CreateCoursePlacesRequestDto request);
}
