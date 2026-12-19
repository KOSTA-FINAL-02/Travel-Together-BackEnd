package com.traveltogether.vote.entity;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.trip.entity.TripMember;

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
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 여행 멤버가 고른 투표 항목. 한 멤버는 한 항목을 한 번만 고른다 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "vote_choice", uniqueConstraints = @UniqueConstraint(columnNames = {"vote_option_id", "trip_member_id"}))
public class VoteChoice extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "vote_choice_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "vote_option_id", nullable = false)
	private VoteOption voteOption;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_member_id", nullable = false)
	private TripMember tripMember;

	private VoteChoice(VoteOption voteOption, TripMember tripMember) {
		this.voteOption = voteOption;
		this.tripMember = tripMember;
	}

	public static VoteChoice of(VoteOption voteOption, TripMember tripMember) {
		return new VoteChoice(voteOption, tripMember);
	}
}
