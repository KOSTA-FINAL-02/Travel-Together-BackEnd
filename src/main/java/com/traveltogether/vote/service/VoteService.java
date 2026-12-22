package com.traveltogether.vote.service;

import java.util.List;

import com.traveltogether.vote.dto.request.CreateVoteChoiceRequestDto;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto;
import com.traveltogether.vote.dto.request.UpdateVoteRequestDto;
import com.traveltogether.vote.dto.response.GetVoteDetailResponseDto;
import com.traveltogether.vote.dto.response.GetVoteResponseDto;

public interface VoteService {

	/**
	 * 투표 생성. 여행의 현재 멤버만 만들 수 있다
	 */
	Long createVote(Long memberId, Long tripId, CreateVoteRequestDto requestDto);

	/**
	 * 여행의 투표 목록 조회 (진행 중 마감 임박 순, 그다음 마감된 투표 최근 마감 순). 여행의 현재 멤버만 볼 수 있다
	 */
	List<GetVoteResponseDto> getVotes(Long memberId, Long tripId);

	/**
	 * 투표 상세 조회. 여행의 현재 멤버만 볼 수 있고, 그 여행의 투표가 아니면 VOTE_NOT_FOUND다
	 */
	GetVoteDetailResponseDto getVote(Long memberId, Long tripId, Long voteId);

	/**
	 * 투표 제목·설명 수정. 투표를 만든 사람만 바꿀 수 있다
	 */
	void updateVote(Long memberId, Long tripId, Long voteId, UpdateVoteRequestDto requestDto);

	/**
	 * 투표 삭제. 투표를 만든 사람만 지울 수 있고 항목과 선택도 함께 지운다
	 */
	void deleteVote(Long memberId, Long tripId, Long voteId);

	/**
	 * 투표하기. 여행의 현재 멤버가 마감 전에만 할 수 있고, 다시 하면 이전 선택을 바꾼다
	 */
	void createVoteChoices(Long memberId, Long tripId, Long voteId, CreateVoteChoiceRequestDto requestDto);
}
