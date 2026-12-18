package com.traveltogether.course.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.entity.CoursePlace;
import com.traveltogether.course.repository.CoursePlaceRepository;
import com.traveltogether.course.service.CoursePlaceService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CoursePlaceServiceImpl implements CoursePlaceService {

	private final CoursePlaceRepository coursePlaceRepository;

	/**
	 * 여행에 속한 코스 장소 조회.
	 * 장소가 없거나 다른 여행의 장소면 COURSE_PLACE_NOT_FOUND. 다른 여행에 그 장소가 있는지 드러내지 않도록 둘을 구분하지 않는다.
	 * coursePlaceId가 null이면 호출하지 않는다.
	 */
	@Override
	@Transactional(readOnly = true)
	public CoursePlace getCoursePlace(Long tripId, Long coursePlaceId) {
		return coursePlaceRepository.findByIdAndCourseTripId(coursePlaceId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.COURSE_PLACE_NOT_FOUND));
	}
}
