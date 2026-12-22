package com.traveltogether.course.service.impl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.entity.Course;
import com.traveltogether.course.event.CourseChangedEvent;
import com.traveltogether.course.repository.CourseRepository;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CourseServiceImpl implements CourseService {

	/** 여행 일수 상한. trip의 CreateTripRequestDto.duration @Max와 같은 값으로 맞춘다. */
	private static final int MAX_DURATION = 14;

	private final CourseRepository courseRepository;
	private final TripMemberService tripMemberService;
	private final ApplicationEventPublisher eventPublisher;

	/**
	 * 여행의 모든 일차 코스 조회. 장소가 없는 일차도 포함한다.
	 * 여행의 현재 멤버가 아니면(여행이 없는 경우 포함) FORBIDDEN.
	 */
	@Override
	@Transactional(readOnly = true)
	public List<GetCourseResponseDto> getCourses(Long tripId, Long memberId) {
		tripMemberService.getActiveTripMember(tripId, memberId);

		return courseRepository.findAllWithPlacesByTripId(tripId).stream()
			.map(GetCourseResponseDto::from)
			.toList();
	}

	/**
	 * 여행 생성 시 일차별 코스 생성. 1일차부터 여행 일수만큼 만든다.
	 * 저장된 Trip을 받아야 한다. 여행 날짜가 정해지지 않았으면 일차 날짜는 비워 둔다.
	 */
	@Override
	@Transactional
	public void createCourses(Trip trip) {
		// 객체를 만들기 전에 막는다. 잘못된 일수면 일차를 만들지 않고 여행 생성도 함께 취소된다.
		if (trip.getDuration() < 1 || trip.getDuration() > MAX_DURATION) {
			throw new CustomException(ErrorCode.INVALID_INPUT);
		}

		LocalDate startDate = trip.getStartDate();
		List<Course> courses = new ArrayList<>();
		for (int day = 1; day <= trip.getDuration(); day++) {
			courses.add(Course.builder()
				.trip(trip)
				.day(day)
				.date(startDate != null ? startDate.plusDays(day - 1) : null)
				.build());
		}
		courseRepository.saveAll(courses);
	}

	/**
	 * 여행 날짜 수정 시 일차별 날짜 수정. n일차는 시작일 + (n - 1)일이다.
	 * 조회한 Course의 값만 바꾸면 트랜잭션이 끝날 때 변경 감지로 저장된다.
	 * 일차를 잠그고 읽어서, 같은 때 들어온 장소 추가가 version을 올려도 낙관적 잠금 충돌이 나지 않는다.
	 * 여러 일차 장소 추가와 같은 course_id 순서로 잠근다. 날짜는 일차(day)로 계산하므로 도는 순서와 관계없다.
	 * 날짜가 실제로 바뀐 일차만 코스 변경 이벤트로 남긴다(커밋된 뒤 코스방으로 나감). 바뀐 일차가 없으면 남기지 않는다.
	 */
	@Override
	@Transactional
	public void updateCourseDates(Trip trip) {
		LocalDate startDate = trip.getStartDate();
		List<Course> changed = new ArrayList<>();
		for (Course course : courseRepository.findWithLockByTripIdOrderByIdAsc(trip.getId())) {
			LocalDate date = startDate != null ? startDate.plusDays(course.getDay() - 1) : null;
			if (!Objects.equals(course.getDate(), date)) {
				course.updateDate(date);
				changed.add(course);
			}
		}
		if (changed.isEmpty()) {
			return;
		}

		// 이 잠금은 version을 바로 올리지 않고 저장할 때 올린다. 새 version을 이벤트에 싣기 위해 지금 저장한다
		courseRepository.flush();
		// 응답에 장소·카테고리가 필요하다. 여행의 모든 일차를 한 번에 채워 일차마다 조회가 나가지 않게 한다
		courseRepository.findAllWithPlacesByTripId(trip.getId());
		eventPublisher.publishEvent(CourseChangedEvent.of(trip.getId(),
			changed.stream().map(GetCourseResponseDto::from).toList()));
	}
}
