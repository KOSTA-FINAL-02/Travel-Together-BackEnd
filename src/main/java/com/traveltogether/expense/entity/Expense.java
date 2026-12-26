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

	// 연결한 코스 장소. 장소 정보를 함께 읽을 일이 없어 다른 도메인 엔티티 대신 id만 둔다
	@Column(name = "course_place_id")
	private Long coursePlaceId;

	// 결제자
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	// 지출명. 코스 장소를 연결하면 장소명이 들어온다. 필수로 바꾸기 전에 등록된 지출은 null일 수 있다
	@Column(name = "title", length = 100)
	private String title;

	// 결제 금액
	@Column(name = "amount", nullable = false)
	private Integer amount;

	// 지출 날짜. 일차에 속하지 않거나(기타) 여행 날짜를 정하기 전에 등록했으면 null이다
	@Column(name = "date")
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
}
