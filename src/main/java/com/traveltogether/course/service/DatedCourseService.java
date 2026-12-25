package com.traveltogether.course.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import com.traveltogether.course.dto.response.GetDatedCourseResponseDto;

public interface DatedCourseService {

	/** 모든 여행에서 그 날짜들의 일차 조회. 장소가 없는 일차는 뺀다 */
	List<GetDatedCourseResponseDto> getCoursesByDates(Collection<LocalDate> dates);
}
