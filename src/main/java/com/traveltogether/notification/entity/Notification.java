package com.traveltogether.notification.entity;

import java.time.LocalDateTime;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.member.entity.Member;
import com.traveltogether.notification.enums.NotificationType;
import com.traveltogether.trip.entity.Trip;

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

/** 알림 목록의 알림 하나. 받는 사람마다 한 행이다 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "notification")
public class Notification extends BaseEntity {

	/** 알림 PK. 커서 조회(before_id)의 기준이다 */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "notification_id")
	private Long id;

	/** 받는 회원 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_id", nullable = false)
	private Trip trip;

	@Enumerated(EnumType.STRING)
	@Column(name = "notification_type", nullable = false, length = 30)
	private NotificationType notificationType;

	/** 투표·지출 id. 정산은 NULL. 대상이 지워져도 알림은 남으므로 FK가 아니다 */
	@Column(name = "target_id")
	private Long targetId;

	@Column(name = "content", nullable = false, length = 255)
	private String content;

	/** 읽은 시각. 안 읽었으면 NULL */
	@Column(name = "read_at")
	private LocalDateTime readAt;

	@Builder
	private Notification(Member member, Trip trip, NotificationType notificationType, Long targetId, String content) {
		this.member = member;
		this.trip = trip;
		this.notificationType = notificationType;
		this.targetId = targetId;
		this.content = content;
	}

	/** 읽음 처리. 이미 읽었으면 처음 읽은 시각을 유지한다 */
	public void read(LocalDateTime now) {
		if (readAt == null) {
			readAt = now;
		}
	}
}
