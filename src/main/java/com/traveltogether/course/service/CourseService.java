package com.traveltogether.course.service;

import java.util.List;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.trip.entity.Trip;

/** 여행 일차별 코스 조회, 생성 기능 */
public interface CourseService {

	/**
	 * 여행의 모든 일차 코스 조회
	 */
	List<GetCourseResponseDto> getCourses(Long tripId, Long memberId);

	/**
	 * 여행 생성 시 일차별 코스 생성 - trip 도메인의 여행 생성에서 호출
	 */
	void createCourses(Trip trip);
}
