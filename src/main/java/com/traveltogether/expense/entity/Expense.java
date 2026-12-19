package com.traveltogether.expense.entity;

import java.time.LocalDate;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.Trip;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** 지출: 여행 중 한 명이 결제한 내역. 인원별 분배는 Settlement가 맡는다 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "expense")
public class Expense extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "expense_id")
	private Long id;

	// 지출이 속한 여행
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	// ponytail: CoursePlace 엔티티가 develop에 병합되면 @ManyToOne(LAZY)으로 바꾼다
	@Column(name = "course_place_id")
	private Long coursePlaceId;

	// 결제자
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	// 코스 장소 없이 기록할 때만 쓴다
	@Column(name = "title", length = 100)
	private String title;

	// 결제 금액
	@Column(name = "amount", nullable = false)
	private Integer amount;

	// 결제한 날짜
	@Column(name = "date", nullable = false)
	private LocalDate date;

	@Builder
	private Expense(Trip trip, Long coursePlaceId, Member member, String title, Integer amount,
		LocalDate date) {
		this.trip = trip;
		this.coursePlaceId = coursePlaceId;
		this.member = member;
		this.title = title;
		this.amount = amount;
		this.date = date;
	}

	/** 지출 내역 수정. 여행이 진행 중일 때도 수정은 허용한다 */
	public void update(Long coursePlaceId, String title, Integer amount, LocalDate date) {
		this.coursePlaceId = coursePlaceId;
		this.title = title;
		this.amount = amount;
		this.date = date;
	}
}
