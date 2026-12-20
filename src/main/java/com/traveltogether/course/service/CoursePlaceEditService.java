package com.traveltogether.course.service;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.dto.request.UpdateCoursePlaceRequestDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;

/** 일차의 장소를 바꾸는 동작(추가·삭제·옮기기). Controller에서만 호출한다 */
public interface CoursePlaceEditService {

	/**
	 * 일차에 장소 추가 - 북마크 줄·일정 추가 화면·장소 상세에서 호출. 담은 장소는 북마크에도 추가한다
	 */
	GetCourseResponseDto createCoursePlaces(Long tripId, Long courseId, Long memberId,
		CreateCoursePlacesRequestDto request);

	/**
	 * 일차에서 장소 삭제 - 일차 화면의 휴지통에서 호출. 지출이 연결된 장소는 거절한다(지출은 결제자가 지출 화면에서 지우거나 연결을 푼다)
	 */
	GetCourseResponseDto deleteCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId);

	/**
	 * 같은 일차 안에서 장소 옮기기 - 일차 화면의 끌어 놓기에서 호출. 구간과 구간 안 순서를 바꾼다
	 */
	GetCourseResponseDto updateCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId,
		UpdateCoursePlaceRequestDto request);
}
