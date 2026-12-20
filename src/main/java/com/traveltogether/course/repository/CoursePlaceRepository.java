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

	/**
	 * 코스 장소 행을 FOR UPDATE로 잠그고 조회한다. 장소를 삭제하기 전 연결된 지출을 확인하는 동안, 새 지출이 연결되지 못하게 막는다.
	 * 지출 등록·수정의 FOR KEY SHARE(getCoursePlace)와 충돌해야 하므로 잠금 종류를 SQL에 직접 쓴다.
	 * JPA PESSIMISTIC_WRITE는 PostgreSQL에서 FOR NO KEY UPDATE로 나갈 수 있는데, 이것은 FOR KEY SHARE와 충돌하지 않는다.
	 * 여행·일차 확인은 호출하는 쪽이 잠근 일차의 목록에서 먼저 끝낸다.
	 */
	@Query(value = "select * from course_place where course_place_id = :coursePlaceId for update", nativeQuery = true)
	Optional<CoursePlace> findWithUpdateLockById(@Param("coursePlaceId") Long coursePlaceId);
}
