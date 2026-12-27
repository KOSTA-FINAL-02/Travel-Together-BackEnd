package com.traveltogether.member.entity;

import com.traveltogether.global.entity.BaseEntity;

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
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회원이 다른 회원을 차단한 기록. 한 방향이다. 저장은 MemberBlockRepository.insertIfAbsent로만 한다 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "member_block")
public class MemberBlock extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "member_block_id")
	private Long id;

	/** 차단한 회원 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	/** 차단당한 회원 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "blocked_member_id", nullable = false)
	private Member blockedMember;
}
