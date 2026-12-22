package com.traveltogether.expense.entity;

import java.time.LocalDateTime;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.member.entity.Member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 정산: 지출 하나에서 참여자 한 명이 결제자에게 보낼 금액. 지출·참여자 조합은 하나만 가능하다 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "settlement", uniqueConstraints = @UniqueConstraint(columnNames = {"expense_id", "member_id"}))
public class Settlement extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "settlement_id")
	private Long id;

	// 정산 대상 지출
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "expense_id", nullable = false)
	private Expense expense;

	// 돈을 보낼 참여자. 받는 사람은 expense의 결제자다
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	// 보낼 금액(기본은 지출 금액의 1/N)
	@Column(name = "amount", nullable = false)
	private Integer amount;

	// 완료일. null이면 미정산
	@Column(name = "ended_at")
	private LocalDateTime endedAt;

	@Builder
	private Settlement(Expense expense, Member member, Integer amount) {
		this.expense = expense;
		this.member = member;
		this.amount = amount;
	}

	/** 정산 완료 처리: 완료일을 기록한다. 같은 요청으로 완료하는 행들은 같은 시각을 넘겨받는다 */
	public void settle(LocalDateTime endedAt) {
		this.endedAt = endedAt;
	}

	/** 정산 완료 되돌리기: 완료일을 비운다 */
	public void cancelSettle() {
		this.endedAt = null;
	}
}
