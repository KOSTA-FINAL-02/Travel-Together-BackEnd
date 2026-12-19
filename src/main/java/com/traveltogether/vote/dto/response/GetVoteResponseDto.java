package com.traveltogether.vote.dto.response;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.vote.entity.Vote;
import com.traveltogether.vote.enums.VoteType;

/** 투표 목록의 한 줄. 참여 인원과 내가 참여했는지를 함께 내려준다 */
public record GetVoteResponseDto(
	@JsonProperty("vote_id") Long voteId,
	@JsonProperty("vote_type") VoteType voteType,
	@JsonProperty("title") String title,
	@JsonProperty("allow_multiple") boolean allowMultiple,
	@JsonProperty("end_at") LocalDateTime endAt,
	@JsonProperty("is_ended") boolean isEnded,
	@JsonProperty("participant_count") long participantCount,
	@JsonProperty("is_voted") boolean isVoted,
	@JsonProperty("creator_nickname") String creatorNickname,
	@JsonProperty("created_at") LocalDateTime createdAt) {

	public static GetVoteResponseDto of(Vote vote, LocalDateTime now, long participantCount, boolean isVoted) {
		return new GetVoteResponseDto(vote.getId(), vote.getVoteType(), vote.getTitle(), vote.isAllowMultiple(),
			vote.getEndAt(), vote.isEnded(now), participantCount, isVoted,
			vote.getTripMember().getMember().getNickname(), vote.getCreatedAt());
	}
}
