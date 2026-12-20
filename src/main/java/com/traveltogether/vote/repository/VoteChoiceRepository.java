package com.traveltogether.vote.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.vote.entity.VoteChoice;

public interface VoteChoiceRepository extends JpaRepository<VoteChoice, Long> {

	/** 투표별 참여 인원 수 */
	interface VoteParticipantCount {
		Long getVoteId();

		Long getParticipantCount();
	}

	/** 항목별 득표 수 */
	interface VoteOptionChoiceCount {
		Long getVoteOptionId();

		Long getChoiceCount();
	}

	/** 투표의 모든 선택 */
	List<VoteChoice> findByVoteOptionVoteId(Long voteId);

	/** 여러 투표의 참여 인원 수. 참여자가 없는 투표는 결과에 없다 */
	@Query("select vc.voteOption.vote.id as voteId, count(distinct vc.tripMember.id) as participantCount "
		+ "from VoteChoice vc where vc.voteOption.vote.id in :voteIds group by vc.voteOption.vote.id")
	List<VoteParticipantCount> countParticipantsByVoteIds(@Param("voteIds") Collection<Long> voteIds);

	/** 여러 투표의 항목별 득표 수. 아무도 고르지 않은 항목은 결과에 없다 */
	@Query("select vc.voteOption.id as voteOptionId, count(vc) as choiceCount "
		+ "from VoteChoice vc where vc.voteOption.vote.id in :voteIds group by vc.voteOption.id")
	List<VoteOptionChoiceCount> countChoicesByVoteIds(@Param("voteIds") Collection<Long> voteIds);

	/** 여러 투표 중 이 여행 멤버가 고른 항목 id */
	@Query("select vc.voteOption.id from VoteChoice vc "
		+ "where vc.voteOption.vote.id in :voteIds and vc.tripMember.id = :tripMemberId")
	List<Long> findSelectedOptionIds(@Param("voteIds") Collection<Long> voteIds,
		@Param("tripMemberId") Long tripMemberId);

	/** 이 여행 멤버가 투표에서 고른 항목을 모두 지운다 (다시 고를 때) */
	@Modifying(flushAutomatically = true)
	@Query("delete from VoteChoice vc where vc.tripMember.id = :tripMemberId "
		+ "and vc.voteOption.id in (select vo.id from VoteOption vo where vo.vote.id = :voteId)")
	void deleteByVoteIdAndTripMemberId(@Param("voteId") Long voteId, @Param("tripMemberId") Long tripMemberId);

	/**
	 * 투표의 선택을 모두 지운다 (투표 삭제 전)
	 * 이미 불러온 선택이 남아 있으면 항목을 지울 때 flush가 실패하므로 영속성 컨텍스트를 비운다
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from VoteChoice vc "
		+ "where vc.voteOption.id in (select vo.id from VoteOption vo where vo.vote.id = :voteId)")
	void deleteByVoteId(@Param("voteId") Long voteId);
}
