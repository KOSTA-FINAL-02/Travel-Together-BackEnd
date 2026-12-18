package com.traveltogether.course.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.course.entity.CoursePlace;

public interface CoursePlaceRepository extends JpaRepository<CoursePlace, Long> {

	/**
	 * 여행에 속한 코스 장소를 조회한다. 장소가 없거나 다른 여행의 장소면 비어 있다.
	 */
	Optional<CoursePlace> findByIdAndCourseTripId(Long id, Long tripId);
}
