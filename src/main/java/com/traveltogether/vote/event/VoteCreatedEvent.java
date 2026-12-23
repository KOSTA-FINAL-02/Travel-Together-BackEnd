package com.traveltogether.vote.event;

/** 투표가 만들어짐. memberId와 nickname은 만든 사람이다 */
public record VoteCreatedEvent(Long tripId, Long voteId, Long memberId, String nickname, String title) {
}
