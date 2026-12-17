package com.traveltogether.course.entity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.trip.entity.Trip;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 여행의 하루 일정. 여행 하나에 일차마다 하나씩 있다.
 */
@Entity
@Table(name = "course", uniqueConstraints = @UniqueConstraint(columnNames = {"trip_id", "day"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Course extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "course_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	@Column(name = "day", nullable = false)
	private Integer day;

	@Column(name = "date")
	private LocalDate date;

	/**
	 * 낙관적 잠금용. Hibernate가 저장할 때 0을 넣고 수정할 때마다 올린다. 코드에서 직접 바꾸지 않는다.
	 */
	@Version
	@Column(name = "version", nullable = false)
	private Long version;

	@OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<CoursePlace> coursePlaces = new ArrayList<>();

	@Builder
	private Course(Trip trip, Integer day, LocalDate date) {
		this.trip = trip;
		this.day = day;
		this.date = date;
	}

	/**
	 * 여행 날짜가 바뀌거나 정해졌을 때 이 일차의 날짜를 바꾼다.
	 */
	public void updateDate(LocalDate date) {
		this.date = date;
	}

	/**
	 * 장소를 이 일차에 담고, 장소 쪽에도 이 일차를 연결한다.
	 * 이미 담긴 장소면 아무것도 하지 않는다. 다른 일차에 속한 장소는 받지 않는다.
	 */
	public void addCoursePlace(CoursePlace coursePlace) {
		// 목록 확인을 먼저 한다. coursePlace.getCourse()가 지연 로딩 프록시이면 같은 일차여도 this와 다른 객체로 보인다.
		if (this.coursePlaces.contains(coursePlace)) {
			return;
		}
		if (coursePlace.getCourse() != null && coursePlace.getCourse() != this) {
			throw new IllegalStateException("다른 일차에 속한 장소는 추가할 수 없습니다.");
		}
		this.coursePlaces.add(coursePlace);
		coursePlace.assignCourse(this);
	}

	/**
	 * 장소를 이 일차에서 뺀다. orphanRemoval로 DB 행도 지워진다.
	 * 목록에서 실제로 뺀 경우에만 장소 쪽 연결을 끊는다.
	 */
	public void removeCoursePlace(CoursePlace coursePlace) {
		if (this.coursePlaces.remove(coursePlace)) {
			coursePlace.assignCourse(null);
		}
	}
}
