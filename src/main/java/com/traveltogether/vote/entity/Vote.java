package com.traveltogether.vote.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.traveltogether.global.entity.BaseEntity;
import com.traveltogether.place.entity.Place;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.vote.enums.VoteType;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 여행방 투표. 만든 사람은 trip_member로 남기고, 여행은 그 trip_member의 여행이다 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "vote")
public class Vote extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "vote_id")
	private Long id;

	/** 투표를 만든 여행 멤버 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "trip_member_id", nullable = false)
	private TripMember tripMember;

	/** 장소 상세에서 만든 투표면 그 장소. 없으면 null */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "place_id")
	private Place place;

	@Enumerated(EnumType.STRING)
	@Column(name = "vote_type", nullable = false, length = 20)
	private VoteType voteType;

	@Column(name = "title", nullable = false, length = 50)
	private String title;

	@Column(name = "description", length = 255)
	private String description;

	@Column(name = "allow_multiple", nullable = false)
	private boolean allowMultiple;

	@Column(name = "end_at", nullable = false)
	private LocalDateTime endAt;

	/** 항목은 투표와 함께 생기고 함께 지워진다 */
	@OneToMany(mappedBy = "vote", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("sortOrder ASC")
	private List<VoteOption> voteOptions = new ArrayList<>();

	@Builder
	private Vote(TripMember tripMember, Place place, VoteType voteType, String title, String description,
		boolean allowMultiple, LocalDateTime endAt) {
		this.tripMember = tripMember;
		this.place = place;
		this.voteType = voteType;
		this.title = title;
		this.description = description;
		this.allowMultiple = allowMultiple;
		this.endAt = endAt;
	}

	/** 항목을 순서대로 붙인다. 순서는 붙인 순서(0부터)다 */
	public void addOption(Place optionPlace, String content) {
		this.voteOptions.add(VoteOption.of(this, optionPlace, content, this.voteOptions.size()));
	}

	/** 제목과 설명을 바꾼다 */
	public void update(String title, String description) {
		this.title = title;
		this.description = description;
	}

	/** 마감 시각이 지났는지 */
	public boolean isEnded(LocalDateTime now) {
		return !now.isBefore(this.endAt);
	}

	/** 이 회원이 만든 투표인지 */
	public boolean isCreatedBy(Long memberId) {
		return this.tripMember.getMember().getId().equals(memberId);
	}

	/** 투표가 속한 여행 id */
	public Long getTripId() {
		return this.tripMember.getTrip().getId();
	}
}
