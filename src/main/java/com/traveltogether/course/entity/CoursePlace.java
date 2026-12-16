package com.traveltogether.course.entity;

import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.global.entity.BaseEntity;
// TODO: Place 엔티티가 develop에 병합되면 주석 해제
// import com.traveltogether.place.entity.Place;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 하루 일정에 담긴 장소 하나. 같은 일차에 같은 장소는 한 번만 담는다.
 */
@Entity
// TODO: Place 엔티티가 develop에 병합되면 주석 해제하고 아래 @Table로 교체
// @Table(name = "course_place", uniqueConstraints = @UniqueConstraint(columnNames = {"course_id", "place_id"}))
@Table(name = "course_place")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CoursePlace extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "course_place_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "course_id", nullable = false)
	private Course course;

	// TODO: Place 엔티티가 develop에 병합되면 주석 해제
	// @ManyToOne(fetch = FetchType.LAZY)
	// @JoinColumn(name = "place_id", nullable = false)
	// private Place place;

	@Enumerated(EnumType.STRING)
	@Column(name = "section", nullable = false, length = 20)
	private CourseSection section;

	@Column(name = "position", nullable = false)
	private Integer position;

	@Column(name = "description", length = 255)
	private String description;

	@Builder
	private CoursePlace(
		// TODO: Place 엔티티가 develop에 병합되면 주석 해제
		// Place place,
		CourseSection section, Integer position, String description) {
		// this.place = place;
		this.section = section;
		this.position = position;
		this.description = description;
	}

	/**
	 * 구간·순서·설명을 바꾼다. 편집 화면의 PUT 저장에서 쓴다.
	 */
	public void update(CourseSection section, Integer position, String description) {
		this.section = section;
		this.position = position;
		this.description = description;
	}

	/**
	 * Course.addCoursePlace()에서만 부른다. 양방향 연결의 반대쪽을 맞춘다.
	 */
	void assignCourse(Course course) {
		this.course = course;
	}
}
