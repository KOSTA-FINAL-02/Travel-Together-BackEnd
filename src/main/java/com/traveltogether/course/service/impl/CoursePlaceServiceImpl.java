package com.traveltogether.course.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.dto.request.CreateCoursePlacesRequestDto;
import com.traveltogether.course.dto.request.UpdateCoursePlaceRequestDto;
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

	/** 구간 안 순서. DB에 position UNIQUE가 없어 같은 번호가 있을 수 있으므로 id로 한 번 더 정렬해 매번 같은 결과를 낸다 */
	private static final Comparator<CoursePlace> POSITION_ORDER =
		Comparator.comparing(CoursePlace::getPosition).thenComparing(CoursePlace::getId);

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
		Course course = getLockedCourse(tripId, courseId, memberId);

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
	 * 일차에서 장소 삭제. 지운 뒤 세 구간 모두 position을 1부터 빈칸 없이 다시 매긴다.
	 * 일차를 잠가서 같은 일차의 다른 동작과 한 요청씩 처리하고, version을 1 올린다.
	 * 지출이 그 장소를 연결하는 중(FOR KEY SHARE)이면 지출 트랜잭션이 끝날 때까지 기다린 뒤 지운다.
	 */
	@Override
	@Transactional
	public GetCourseResponseDto deleteCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId) {
		Course course = getLockedCourse(tripId, courseId, memberId);
		// 장소·카테고리를 한 번에 채운다. 대상 찾기와 응답 만들기에 함께 쓴다
		courseRepository.findWithPlacesById(courseId);
		CoursePlace target = findCoursePlace(course, coursePlaceId);

		course.removeCoursePlace(target);
		// DELETE를 번호 UPDATE보다 먼저 보낸다. 그대로 두면 Hibernate는 UPDATE를 먼저 보내고,
		// 같은 구간 장소 행을 먼저 잡은 채 CASCADE로 지출 행을 기다려 지출 수정과 엇갈릴 수 있다
		courseRepository.flush();

		for (CourseSection section : CourseSection.values()) {
			assignPositions(section, getSortedPlaces(course, section, null));
		}
		return GetCourseResponseDto.from(course);
	}

	/**
	 * 같은 일차 안에서 장소 옮기기. 요청한 순번이 범위를 넘으면 맨 앞이나 맨 끝으로 맞춘다(clamp).
	 * 옮긴 뒤 세 구간 모두 position을 1부터 빈칸 없이 다시 매긴다. 메모(description)는 바꾸지 않는다.
	 * 일차를 잠가서 같은 일차의 다른 동작과 한 요청씩 처리하고, version을 1 올린다.
	 */
	@Override
	@Transactional
	public GetCourseResponseDto updateCoursePlace(Long tripId, Long courseId, Long coursePlaceId, Long memberId,
		UpdateCoursePlaceRequestDto request) {
		Course course = getLockedCourse(tripId, courseId, memberId);
		courseRepository.findWithPlacesById(courseId);
		CoursePlace target = findCoursePlace(course, coursePlaceId);

		CourseSection targetSection = request.section();
		List<CoursePlace> targetSectionPlaces = getSortedPlaces(course, targetSection, target);
		targetSectionPlaces.add(getInsertIndex(targetSectionPlaces, request.position()), target);
		assignPositions(targetSection, targetSectionPlaces);

		// 원래 구간을 포함한 나머지 구간도 빈칸 없이 맞춘다. 번호가 그대로인 줄은 UPDATE가 나가지 않는다
		for (CourseSection section : CourseSection.values()) {
			if (section != targetSection) {
				assignPositions(section, getSortedPlaces(course, section, null));
			}
		}
		return GetCourseResponseDto.from(course);
	}

	/**
	 * 여행 멤버인지 확인하고 일차를 잠근다. 잠글 때 version이 1 오른다.
	 * 일차의 장소를 바꾸는 동작(추가·삭제·옮기기)은 모두 이것으로 시작해 같은 순서로 잠근다.
	 */
	private Course getLockedCourse(Long tripId, Long courseId, Long memberId) {
		tripMemberService.getActiveTripMember(tripId, memberId);
		return courseRepository.findWithLockByIdAndTripId(courseId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.COURSE_NOT_FOUND));
	}

	/**
	 * 잠근 일차의 장소 목록에서 찾는다. 없거나 다른 일차·여행의 장소면 COURSE_PLACE_NOT_FOUND(둘을 구분하지 않는다).
	 * Long은 ==로 비교하면 -128~127 밖에서 같은 값도 다르게 보이므로 Objects.equals로 비교한다.
	 */
	private CoursePlace findCoursePlace(Course course, Long coursePlaceId) {
		return course.getCoursePlaces().stream()
			.filter(coursePlace -> Objects.equals(coursePlace.getId(), coursePlaceId))
			.findFirst()
			.orElseThrow(() -> new CustomException(ErrorCode.COURSE_PLACE_NOT_FOUND));
	}

	/**
	 * 그 구간의 장소를 순서대로 담은 수정 가능한 목록. excluded는 뺀다(옮길 장소, 없으면 null)
	 */
	private List<CoursePlace> getSortedPlaces(Course course, CourseSection section, CoursePlace excluded) {
		return course.getCoursePlaces().stream()
			.filter(coursePlace -> coursePlace.getSection() == section && coursePlace != excluded)
			.sorted(POSITION_ORDER)
			.collect(Collectors.toCollection(ArrayList::new));
	}

	/**
	 * 요청한 순번(1부터)을 목록에 넣을 위치(0부터)로 바꾼다. 1보다 작으면 맨 앞, 맨 끝보다 크면 맨 끝.
	 * 옮길 장소를 뺀 목록이라 같은 구간이든 다른 구간이든 맨 끝은 "목록 크기 + 1"번째다.
	 * 옮기기 방식을 이웃 기준으로 바꾸면(2-8) 이 계산만 바꾼다.
	 */
	private int getInsertIndex(List<CoursePlace> sectionPlaces, int requestedPosition) {
		return Math.clamp(requestedPosition, 1, sectionPlaces.size() + 1) - 1;
	}

	/**
	 * 목록 순서대로 position을 1부터 매긴다
	 */
	private void assignPositions(CourseSection section, List<CoursePlace> sectionPlaces) {
		for (int i = 0; i < sectionPlaces.size(); i++) {
			sectionPlaces.get(i).move(section, i + 1);
		}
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
