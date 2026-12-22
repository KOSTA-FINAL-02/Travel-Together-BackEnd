package com.traveltogether.course.entity;

import com.traveltogether.course.enums.CourseSection;
import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.place.entity.Place;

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
 * 하루 일정에 담긴 장소 하나. 같은 일차에 같은 장소를 여러 번 담을 수 있으므로 장소 하나는 course_place_id로 가리킨다.
 */
@Entity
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

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "place_id", nullable = false)
	private Place place;

	@Enumerated(EnumType.STRING)
	@Column(name = "section", nullable = false, length = 20)
	private CourseSection section;

	@Column(name = "position", nullable = false)
	private Integer position;

	@Column(name = "description", length = 255)
	private String description;

	@Builder
	private CoursePlace(Place place, CourseSection section, Integer position, String description) {
		this.place = place;
		this.section = section;
		this.position = position;
		this.description = description;
	}

	/**
	 * 같은 일차 안에서 구간과 구간 안 순서를 바꾼다. 메모는 그대로 둔다.
	 * 옮기기와, 삭제·옮기기 뒤 번호를 1부터 다시 매길 때 쓴다. 범위 맞추기(clamp)는 Service에서 끝낸 값을 받는다.
	 */
	public void move(CourseSection section, Integer position) {
		if (section == null || position == null || position < 1) {
			throw new IllegalArgumentException("구간은 필수이고 순서는 1 이상이어야 합니다.");
		}
		this.section = section;
		this.position = position;
	}

	/**
	 * Course.addCoursePlace()에서만 부른다. 양방향 연결의 반대쪽을 맞춘다.
	 */
	void assignCourse(Course course) {
		this.course = course;
	}
}
