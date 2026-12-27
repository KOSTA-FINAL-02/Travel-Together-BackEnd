package com.traveltogether.report.entity;

import java.time.LocalDateTime;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.member.entity.Member;
import com.traveltogether.report.enums.ReportReason;
import com.traveltogether.report.enums.ReportTargetType;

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

/** 신고. 작성자가 글을 고치거나 지워도 확인할 수 있게, 신고한 때의 내용과 작성자를 함께 남긴다 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "report")
public class Report extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "report_id")
	private Long id;

	/** 신고한 회원 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	/** 신고당한 글의 작성자. AI 비서의 답은 NULL */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reported_member_id")
	private Member reportedMember;

	@Enumerated(EnumType.STRING)
	@Column(name = "target_type", nullable = false, length = 30)
	private ReportTargetType targetType;

	/** 후기나 메시지의 id. AI 비서의 답은 NULL */
	@Column(name = "target_id")
	private Long targetId;

	/** 신고한 때의 글 내용 */
	@Column(name = "content", nullable = false)
	private String content;

	@Enumerated(EnumType.STRING)
	@Column(name = "reason", nullable = false, length = 20)
	private ReportReason reason;

	/** 신고한 회원이 적은 자세한 내용. 적지 않았으면 NULL */
	@Column(name = "detail", length = 500)
	private String detail;

	/** 운영자가 처리한 시각. 아직이면 NULL. DB에서 직접 채운다 */
	@Column(name = "handled_at")
	private LocalDateTime handledAt;

	@Builder
	private Report(Member member, Member reportedMember, ReportTargetType targetType, Long targetId, String content,
		ReportReason reason, String detail) {
		this.member = member;
		this.reportedMember = reportedMember;
		this.targetType = targetType;
		this.targetId = targetId;
		this.content = content;
		this.reason = reason;
		this.detail = detail;
	}
}
