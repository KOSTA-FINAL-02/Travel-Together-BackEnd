package com.traveltogether.course.service.impl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.entity.Course;
import com.traveltogether.course.repository.CourseRepository;
import com.traveltogether.course.service.CourseService;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CourseServiceImpl implements CourseService {

	private final CourseRepository courseRepository;
	private final TripMemberService tripMemberService;

	/**
	 * 여행의 모든 일차 코스 조회. 장소가 없는 일차도 포함한다.
	 * 여행 멤버가 아니면(여행이 없는 경우 포함) FORBIDDEN.
	 */
	@Override
	@Transactional(readOnly = true)
	public List<GetCourseResponseDto> getCourses(Long tripId, Long memberId) {
		tripMemberService.getTripMember(tripId, memberId);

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
}
