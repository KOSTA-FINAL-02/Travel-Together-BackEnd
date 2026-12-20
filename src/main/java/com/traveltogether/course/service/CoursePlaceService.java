package com.traveltogether.course.service;

import com.traveltogether.course.entity.CoursePlace;

/** 다른 도메인이 부르는 코스 장소 조회. 편집 동작은 CoursePlaceEditService */
public interface CoursePlaceService {

	/**
	 * 여행에 속한 코스 장소 조회 - expense 도메인의 지출 등록·수정에서 호출
	 */
	CoursePlace getCoursePlace(Long tripId, Long coursePlaceId);
}
