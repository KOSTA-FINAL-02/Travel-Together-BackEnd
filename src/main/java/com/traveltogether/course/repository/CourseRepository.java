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
	 * 여행의 일차를 course_id 순으로 잠그고 조회한다. 여행 날짜가 바뀌어 일차별 날짜를 맞출 때 쓴다.
	 * 장소 추가와 같은 일차 잠금을 써서, 동시에 오면 한쪽이 끝날 때까지 기다린 뒤 최신 version으로 처리한다.
	 * version은 강제로 올리지 않고, 날짜가 실제로 바뀐 일차만 평소대로 오른다.
	 * 여러 일차를 잠그는 곳(여러 일차 장소 추가 포함)은 모두 course_id 순서로 잠가, 서로 기다리는 교착 상태를 막는다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	List<Course> findWithLockByTripIdOrderByIdAsc(Long tripId);

	/**
	 * 여행에 속한 일차를 잠그고 조회한다. 장소 추가처럼 일차의 장소 순서를 바꾸는 작업에서 쓴다.
	 * 행을 잠그는 동안 같은 일차를 바꾸려는 다른 요청은 기다린다. 잠글 때 version이 1 오른다.
	 */
	@Lock(LockModeType.PESSIMISTIC_FORCE_INCREMENT)
	Optional<Course> findWithLockByIdAndTripId(Long id, Long tripId);

	/**
	 * 일차 하나를 코스 장소·장소·카테고리까지 한 번에 조회한다. 잠금은 걸지 않는다.
	 * 장소를 추가한 뒤 응답을 만들 때, 지연 로딩으로 장소마다 조회가 나가지 않도록 미리 채우는 데 쓴다.
	 */
	@Query("""
		select c from Course c
		left join fetch c.coursePlaces cp
		left join fetch cp.place p
		left join fetch p.category
		where c.id = :courseId
		""")
	Optional<Course> findWithPlacesById(@Param("courseId") Long courseId);
}
