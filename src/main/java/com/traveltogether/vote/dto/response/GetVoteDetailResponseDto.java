package com.traveltogether.vote.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Place;
import com.traveltogether.vote.entity.Vote;
import com.traveltogether.vote.entity.VoteOption;
import com.traveltogether.vote.enums.VoteType;

/** 투표 상세. 항목별 득표 수와 내가 고른 항목을 함께 내려준다 */
public record GetVoteDetailResponseDto(
	@JsonProperty("vote_id") Long voteId,
	@JsonProperty("trip_id") Long tripId,
	@JsonProperty("vote_type") VoteType voteType,
	@JsonProperty("title") String title,
	@JsonProperty("description") String description,
	@JsonProperty("place_id") Long placeId,
	@JsonProperty("place_name") String placeName,
	@JsonProperty("allow_multiple") boolean allowMultiple,
	@JsonProperty("end_at") LocalDateTime endAt,
	@JsonProperty("is_ended") boolean isEnded,
	@JsonProperty("creator_member_id") Long creatorMemberId,
	@JsonProperty("creator_nickname") String creatorNickname,
	@JsonProperty("is_mine") boolean isMine,
	@JsonProperty("participant_count") long participantCount,
	@JsonProperty("created_at") LocalDateTime createdAt,
	@JsonProperty("options") List<VoteOptionSummary> options) {

	/** 투표 항목. PLACE 투표는 place_id·place_name이 있고 content는 비어 있을 수 있다 */
	public record VoteOptionSummary(
		@JsonProperty("vote_option_id") Long voteOptionId,
		@JsonProperty("content") String content,
		@JsonProperty("place_id") Long placeId,
		@JsonProperty("place_name") String placeName,
		@JsonProperty("choice_count") long choiceCount,
		@JsonProperty("is_selected") boolean isSelected) {

		public static VoteOptionSummary of(VoteOption option, long choiceCount, boolean isSelected) {
			Place place = option.getPlace();
			return new VoteOptionSummary(option.getId(), option.getContent(),
				place != null ? place.getId() : null, place != null ? place.getPlaceName() : null,
				choiceCount, isSelected);
		}
	}

	public static GetVoteDetailResponseDto of(Vote vote, Long memberId, LocalDateTime now, long participantCount,
		List<VoteOptionSummary> options) {
		Place place = vote.getPlace();
		return new GetVoteDetailResponseDto(vote.getId(), vote.getTripId(), vote.getVoteType(), vote.getTitle(),
			vote.getDescription(), place != null ? place.getId() : null, place != null ? place.getPlaceName() : null,
			vote.isAllowMultiple(), vote.getEndAt(), vote.isEnded(now), vote.getTripMember().getMember().getId(),
			vote.getTripMember().getMember().getNickname(), vote.isCreatedBy(memberId), participantCount,
			vote.getCreatedAt(), options);
	}
}
