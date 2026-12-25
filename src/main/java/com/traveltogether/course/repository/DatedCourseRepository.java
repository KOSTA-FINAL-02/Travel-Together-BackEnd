package com.traveltogether.course.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.traveltogether.course.entity.Course;

/** 여행과 관계없이 날짜로 일차를 찾는다 */
public interface DatedCourseRepository extends Repository<Course, Long> {

	/** 장소가 담긴 일차만 장소·카테고리까지 한 번에 조회한다 */
	@Query("""
		select c from Course c
		join fetch c.coursePlaces cp
		join fetch cp.place p
		left join fetch p.category
		where c.date in :dates
		order by c.id
		""")
	List<Course> findAllWithPlacesByDateIn(@Param("dates") Collection<LocalDate> dates);
}
