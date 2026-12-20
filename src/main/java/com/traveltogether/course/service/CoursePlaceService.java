package com.traveltogether.course.service;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.dto.request.UpdateCoursePlaceRequestDto;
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

	/**
	 * 일차에서 장소 삭제 - 일차 화면의 휴지통에서 호출. 연결된 지출도 DB 규칙(CASCADE)으로 함께 지워진다
	 */
	GetCourseResponseDto deleteCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId);

	/**
	 * 같은 일차 안에서 장소 옮기기 - 일차 화면의 끌어 놓기에서 호출. 구간과 구간 안 순서를 바꾼다
	 */
	GetCourseResponseDto updateCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId,
		UpdateCoursePlaceRequestDto request);
}
