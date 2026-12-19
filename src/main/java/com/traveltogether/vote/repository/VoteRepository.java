package com.traveltogether.vote.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.vote.entity.Vote;

public interface VoteRepository extends JpaRepository<Vote, Long> {

	/** 여행의 투표 목록. 만든 사람까지 함께 불러온다. 최신순 */
	@EntityGraph(attributePaths = {"tripMember", "tripMember.member"})
	List<Vote> findByTripMemberTripIdOrderByCreatedAtDesc(Long tripId);

	/** 여행에 속한 투표 하나. 만든 사람까지 함께 불러온다. 다른 여행의 투표면 비어 있다 */
	@EntityGraph(attributePaths = {"tripMember", "tripMember.member"})
	Optional<Vote> findByIdAndTripMemberTripId(Long voteId, Long tripId);
}
