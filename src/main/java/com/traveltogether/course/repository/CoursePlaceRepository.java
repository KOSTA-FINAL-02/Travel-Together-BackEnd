package com.traveltogether.course.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.course.entity.CoursePlace;

public interface CoursePlaceRepository extends JpaRepository<CoursePlace, Long> {

	/**
	 * 여행에 속한 코스 장소를 조회하면서, 트랜잭션이 끝날 때까지 그 행이 지워지지 않게 잠근다(FOR KEY SHARE).
	 * 구간·순서 UPDATE와는 충돌하지 않는다. 지출 연결 확인용이다. 장소가 없거나 다른 여행의 장소면 비어 있다.
	 */
	@Query(value = """
		select cp.*
		from course_place cp
		join course c on c.course_id = cp.course_id
		where cp.course_place_id = :coursePlaceId
		  and c.trip_id = :tripId
		for key share of cp
		""", nativeQuery = true)
	Optional<CoursePlace> findWithKeyShareLockByIdAndTripId(@Param("coursePlaceId") Long coursePlaceId,
		@Param("tripId") Long tripId);
}
