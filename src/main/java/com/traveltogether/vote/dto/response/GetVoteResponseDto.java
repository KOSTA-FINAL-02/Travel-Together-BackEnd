package com.traveltogether.vote.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Place;
import com.traveltogether.vote.entity.Vote;
import com.traveltogether.vote.entity.VoteOption;
import com.traveltogether.vote.enums.VoteType;

/**
 * 투표 목록의 카드 한 장. 항목별 득표 수, 내가 고른 항목, 이긴 항목을 함께 내려준다
 * participant_count / member_count가 카드의 "3/4"다
 */
public record GetVoteResponseDto(
	@JsonProperty("vote_id") Long voteId,
	@JsonProperty("vote_type") VoteType voteType,
	@JsonProperty("title") String title,
	@JsonProperty("description") String description,
	@JsonProperty("place") VotePlaceSummary place,
	@JsonProperty("allow_multiple") boolean allowMultiple,
	@JsonProperty("end_at") LocalDateTime endAt,
	@JsonProperty("is_ended") boolean isEnded,
	@JsonProperty("participant_count") long participantCount,
	@JsonProperty("member_count") long memberCount,
	@JsonProperty("is_voted") boolean isVoted,
	@JsonProperty("creator_nickname") String creatorNickname,
	@JsonProperty("created_at") LocalDateTime createdAt,
	@JsonProperty("options") List<VoteOptionResult> options) {

	/**
	 * 투표 항목과 결과
	 * is_selected는 내가 고른 항목, is_winner는 마감된 투표에서 가장 많이 득표한 항목이다(동점이면 모두, 0표면 없음)
	 */
	public record VoteOptionResult(
		@JsonProperty("vote_option_id") Long voteOptionId,
		@JsonProperty("content") String content,
		@JsonProperty("place") VotePlaceSummary place,
		@JsonProperty("choice_count") long choiceCount,
		@JsonProperty("is_selected") boolean isSelected,
		@JsonProperty("is_winner") boolean isWinner) {

		public static VoteOptionResult of(VoteOption option, long choiceCount, boolean isSelected, boolean isWinner) {
			return new VoteOptionResult(option.getId(), option.getContent(), VotePlaceSummary.from(option.getPlace()),
				choiceCount, isSelected, isWinner);
		}
	}

	/** 카드에 보이는 장소 정보. 지역·분류가 없는 장소는 그 값이 null이다 */
	public record VotePlaceSummary(
		@JsonProperty("place_id") Long placeId,
		@JsonProperty("place_name") String placeName,
		@JsonProperty("thumbnail_url") String thumbnailUrl,
		@JsonProperty("region_name") String regionName,
		@JsonProperty("category_name") String categoryName) {

		/** 장소가 없으면 null을 돌려준다 */
		public static VotePlaceSummary from(Place place) {
			if (place == null) {
				return null;
			}
			return new VotePlaceSummary(place.getId(), place.getPlaceName(), place.getThumbnailUrl(),
				place.getRegion() != null ? place.getRegion().getRegionName() : null,
				place.getCategory() != null ? place.getCategory().getCategoryName() : null);
		}
	}

	public static GetVoteResponseDto of(Vote vote, LocalDateTime now, long participantCount, long memberCount,
		List<VoteOptionResult> options) {
		boolean isVoted = options.stream().anyMatch(VoteOptionResult::isSelected);
		return new GetVoteResponseDto(vote.getId(), vote.getVoteType(), vote.getTitle(), vote.getDescription(),
			VotePlaceSummary.from(vote.getPlace()), vote.isAllowMultiple(), vote.getEndAt(), vote.isEnded(now),
			participantCount, memberCount, isVoted, vote.getTripMember().getMember().getNickname(),
			vote.getCreatedAt(), options);
	}
}
