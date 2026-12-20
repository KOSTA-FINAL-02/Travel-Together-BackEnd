package com.traveltogether.vote.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.vote.entity.VoteOption;

public interface VoteOptionRepository extends JpaRepository<VoteOption, Long> {

	/** 투표의 항목을 순서대로. 항목 장소까지 함께 불러온다 */
	@EntityGraph(attributePaths = "place")
	List<VoteOption> findByVoteIdOrderBySortOrderAsc(Long voteId);

	/** 여러 투표의 항목을 순서대로. 항목 장소(지역·분류까지)를 함께 불러온다. 투표 목록에서 쓴다 */
	@EntityGraph(attributePaths = {"place", "place.region", "place.category"})
	List<VoteOption> findByVoteIdInOrderBySortOrderAsc(Collection<Long> voteIds);
}
