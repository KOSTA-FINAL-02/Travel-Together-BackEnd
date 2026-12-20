package com.traveltogether.course.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.entity.CoursePlace;
import com.traveltogether.course.repository.CoursePlaceRepository;
import com.traveltogether.course.service.CoursePlaceService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 다른 도메인(지출)이 부르는 코스 장소 조회. Repository만 쓰고 다른 도메인 Service를 받지 않는다.
 * 지출 Service가 이것을 받으므로, 여기서 지출 Service를 받으면 순환 참조가 된다. 편집 동작은 CoursePlaceEditService에 둔다.
 */
@Service
@RequiredArgsConstructor
public class CoursePlaceServiceImpl implements CoursePlaceService {

	private final CoursePlaceRepository coursePlaceRepository;

	/**
	 * 여행에 속한 코스 장소 조회.
	 * 장소가 없거나 다른 여행의 장소면 COURSE_PLACE_NOT_FOUND. 다른 여행에 그 장소가 있는지 드러내지 않도록 둘을 구분하지 않는다.
	 * coursePlaceId가 null이면 호출하지 않는다.
	 * 지출이 연결하는 동안 장소가 지워져 FK 위반(500)이 나지 않도록 그 행을 FOR KEY SHARE로 잠근다.
	 * 잠금은 호출한 쪽(지출 등록·수정) 트랜잭션이 끝날 때 풀린다. 읽기 전용 트랜잭션에서는 잠금 조회가 안 되므로 readOnly를 두지 않는다.
	 */
	@Override
	@Transactional
	public CoursePlace getCoursePlace(Long tripId, Long coursePlaceId) {
		return coursePlaceRepository.findWithKeyShareLockByIdAndTripId(coursePlaceId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.COURSE_PLACE_NOT_FOUND));
	}
}
