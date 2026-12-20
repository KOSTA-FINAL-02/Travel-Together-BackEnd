package com.traveltogether.vote.entity;

import com.traveltogether.place.entity.Place;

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

/** 투표 항목. 투표와 함께 생기는 테이블이라 BaseEntity를 상속하지 않는다 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "vote_option")
public class VoteOption {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "vote_option_id")
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "vote_id", nullable = false)
	private Vote vote;

	/** PLACE 투표의 항목 장소. 그 밖의 투표는 null */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "place_id")
	private Place place;

	/** 항목 글. PLACE 투표는 null일 수 있다 */
	@Column(name = "content", length = 100)
	private String content;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	private VoteOption(Vote vote, Place place, String content, int sortOrder) {
		this.vote = vote;
		this.place = place;
		this.content = content;
		this.sortOrder = sortOrder;
	}

	static VoteOption of(Vote vote, Place place, String content, int sortOrder) {
		return new VoteOption(vote, place, content, sortOrder);
	}
}
