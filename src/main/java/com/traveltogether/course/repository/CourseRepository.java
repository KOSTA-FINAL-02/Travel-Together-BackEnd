package com.traveltogether.course.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.course.entity.Course;

import jakarta.persistence.LockModeType;

public interface CourseRepository extends JpaRepository<Course, Long> {

	/**
	 * 여행의 모든 일차를 코스 장소·장소·카테고리까지 한 번에 조회한다.
	 * 장소가 없는 일차도 나오도록 left join을 쓰고, 일차 순으로 정렬한다.
	 */
	@Query("""
		select c from Course c
		left join fetch c.coursePlaces cp
		left join fetch cp.place p
		left join fetch p.category
		where c.trip.id = :tripId
		order by c.day
		""")
	List<Course> findAllWithPlacesByTripId(@Param("tripId") Long tripId);

	/**
	 * 여행의 일차만 일차 순으로 조회한다. 여행 날짜가 바뀌어 일차별 날짜를 맞출 때 쓴다.
	 */
	List<Course> findByTripIdOrderByDayAsc(Long tripId);

	/**
	 * 여행에 속한 일차를 잠그고 조회한다. 장소 추가처럼 일차의 장소 순서를 바꾸는 작업에서 쓴다.
	 * 행을 잠그는 동안 같은 일차를 바꾸려는 다른 요청은 기다린다. 잠글 때 version이 1 오른다.
	 */
	@Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
	Optional<Course> findWithLockByIdAndTripId(Long id, Long tripId);
}
