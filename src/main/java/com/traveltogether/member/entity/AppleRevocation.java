package com.traveltogether.member.entity;

import com.traveltogether.global.entity.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 아직 끊지 못한 Apple 연결. 탈퇴할 때 만들고, 연결을 끊으면 지운다 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "apple_revocation")
public class AppleRevocation extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "apple_revocation_id")
	private Long id;

	@Column(name = "refresh_token", nullable = false, columnDefinition = "TEXT")
	private String refreshToken;

	@Builder
	public AppleRevocation(String refreshToken) {
		this.refreshToken = refreshToken;
	}
}
