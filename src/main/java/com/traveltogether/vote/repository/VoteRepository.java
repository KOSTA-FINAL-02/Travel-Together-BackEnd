package com.traveltogether.vote.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.traveltogether.vote.entity.Vote;

import jakarta.persistence.LockModeType;

public interface VoteRepository extends JpaRepository<Vote, Long> {

	/** 여행의 투표 목록. 만든 사람과 투표 장소(지역·분류까지)를 함께 불러온다. 정렬은 서비스에서 한다 */
	@EntityGraph(attributePaths = {"tripMember", "tripMember.member", "place", "place.region", "place.category"})
	List<Vote> findByTripMemberTripId(Long tripId);

	/** 여행에 속한 투표 하나. 만든 사람까지 함께 불러온다. 다른 여행의 투표면 비어 있다 */
	@EntityGraph(attributePaths = {"tripMember", "tripMember.member"})
	Optional<Vote> findByIdAndTripMemberTripId(Long voteId, Long tripId);

	/**
	 * 여행에 속한 투표 하나를 잠그고 조회한다. 투표하기와 투표 삭제에서 쓴다.
	 * 같은 투표에 동시에 낸 선택은 한쪽이 끝날 때까지 기다리므로, 뒤에 온 요청의 삭제가 앞 요청이 저장한 선택까지 지운다.
	 * 잠금 쿼리에 바깥 조인이 붙지 않도록 만든 사람은 함께 불러오지 않는다
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Vote> findWithLockByIdAndTripMemberTripId(Long voteId, Long tripId);
}
