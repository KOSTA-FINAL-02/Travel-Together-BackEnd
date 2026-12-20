package com.traveltogether.course.service.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.entity.Course;
import com.traveltogether.course.entity.CoursePlace;
import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.course.repository.CoursePlaceRepository;
import com.traveltogether.course.repository.CourseRepository;
import com.traveltogether.course.service.CoursePlaceService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CoursePlaceServiceImpl implements CoursePlaceService {

	/** 하루 일정에 담을 수 있는 장소 수 */
	private static final int MAX_PLACES_PER_COURSE = 20;

	private final CoursePlaceRepository coursePlaceRepository;
	private final CourseRepository courseRepository;
	private final TripMemberService tripMemberService;
	private final PlaceService placeService;
	private final BookmarkService bookmarkService;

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

	/**
	 * 일차에 장소 추가. 요청 순서대로 DINNER 맨 끝에 붙이고, 같은 장소도 한 줄 더 추가한다.
	 * 일차를 잠가서 같은 일차의 동시 추가는 한 요청씩 처리하고, version을 1 올린다.
	 * 없는 장소가 하나라도 있으면 예외로 전체가 롤백되어 아무것도 추가되지 않는다.
	 */
	@Override
	@Transactional
	public GetCourseResponseDto createCoursePlaces(Long tripId, Long courseId, Long memberId,
		CreateCoursePlacesRequestDto request) {
		tripMemberService.getActiveTripMember(tripId, memberId);

		Course course = courseRepository.findWithLockByIdAndTripId(courseId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.COURSE_NOT_FOUND));

		// 잠근 뒤에 세야 동시 요청이 함께 상한을 넘지 않는다
		List<Long> placeIds = request.placeIds();
		if (course.getCoursePlaces().size() + placeIds.size() > MAX_PLACES_PER_COURSE) {
			throw new CustomException(ErrorCode.COURSE_PLACE_LIMIT_EXCEEDED);
		}

		// 요청 배열은 최대 10곳이라 PK 조회도 최대 10번이다. 같은 id는 다시 조회하지 않는다
		Map<Long, Place> places = new HashMap<>();
		for (Long placeId : placeIds) {
			places.computeIfAbsent(placeId, placeService::getPlace);
		}

		// 북마크는 id 순서로 넣는다. 같은 여행의 다른 일차에 [A, B]와 [B, A]가 동시에 오면 서로의 INSERT를 기다리는 교착 상태가 생긴다
		bookmarkService.createBookmarksIfAbsent(tripId, new TreeSet<>(placeIds));

		int position = getNextPosition(course, CourseSection.DINNER);
		for (Long placeId : placeIds) {
			course.addCoursePlace(CoursePlace.builder()
				.place(places.get(placeId))
				.section(CourseSection.DINNER)
				.position(position++)
				.build());
		}

		// 새 course_place_id를 응답에 싣기 위해 INSERT를 지금 실행한다
		courseRepository.flush();
		// 같은 영속 객체에 장소·카테고리를 한 번에 채워, 응답을 만들 때 장소마다 조회가 나가지 않게 한다
		courseRepository.findWithPlacesById(courseId);
		return GetCourseResponseDto.from(course);
	}

	/**
	 * 그 구간의 마지막 position + 1. 구간이 비어 있으면 1
	 */
	private int getNextPosition(Course course, CourseSection section) {
		return course.getCoursePlaces().stream()
			.filter(coursePlace -> coursePlace.getSection() == section)
			.mapToInt(CoursePlace::getPosition)
			.max()
			.orElse(0) + 1;
	}
}
