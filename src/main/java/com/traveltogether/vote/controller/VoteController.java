package com.traveltogether.vote.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.vote.dto.request.CreateVoteChoiceRequestDto;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto;
import com.traveltogether.vote.dto.request.UpdateVoteRequestDto;
import com.traveltogether.vote.dto.response.GetVoteDetailResponseDto;
import com.traveltogether.vote.dto.response.GetVoteResponseDto;
import com.traveltogether.vote.service.VoteService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 투표 API: 여행방 투표 생성·조회·수정·삭제와 투표하기
 * 투표는 여행에 속하므로 모두 여행 경로 아래에 둔다. 경로의 여행에 속하지 않은 투표 id는 404다
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}/votes")
public class VoteController {

	private final VoteService voteService;

	/**
	 * 투표 생성
	 * 응답 data는 만든 투표 id다
	 */
	@PostMapping
	public ResponseEntity<BaseResponseDto<Long>> createVote(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @Valid @RequestBody CreateVoteRequestDto requestDto) {

		Long voteId = voteService.createVote(member.memberId(), tripId, requestDto);
		return BaseResponseDto.created(voteId, "투표가 생성되었습니다.");
	}

	/**
	 * 여행의 투표 목록 조회 (진행 중 마감 임박 순, 그다음 마감된 투표 최근 마감 순)
	 */
	@GetMapping
	public ResponseEntity<BaseResponseDto<List<GetVoteResponseDto>>> getVotes(
		@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId) {

		return BaseResponseDto.ok(voteService.getVotes(member.memberId(), tripId));
	}

	/**
	 * 투표 상세 조회
	 */
	@GetMapping("/{vote_id}")
	public ResponseEntity<BaseResponseDto<GetVoteDetailResponseDto>> getVote(
		@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId,
		@PathVariable("vote_id") Long voteId) {

		return BaseResponseDto.ok(voteService.getVote(member.memberId(), tripId, voteId));
	}

	/**
	 * 투표 제목·설명 수정
	 */
	@PutMapping("/{vote_id}")
	public ResponseEntity<BaseResponseDto<Void>> updateVote(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @PathVariable("vote_id") Long voteId,
		@Valid @RequestBody UpdateVoteRequestDto requestDto) {

		voteService.updateVote(member.memberId(), tripId, voteId, requestDto);
		return BaseResponseDto.ok(null);
	}

	/**
	 * 투표 삭제
	 */
	@DeleteMapping("/{vote_id}")
	public ResponseEntity<BaseResponseDto<Void>> deleteVote(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @PathVariable("vote_id") Long voteId) {

		voteService.deleteVote(member.memberId(), tripId, voteId);
		return BaseResponseDto.ok(null);
	}

	/**
	 * 투표하기
	 * 고른 항목 id 목록을 보낸다. 다시 보내면 이전 선택을 이 목록으로 바꾼다
	 */
	@PostMapping("/{vote_id}/choices")
	public ResponseEntity<BaseResponseDto<Void>> createVoteChoices(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @PathVariable("vote_id") Long voteId,
		@Valid @RequestBody CreateVoteChoiceRequestDto requestDto) {

		voteService.createVoteChoices(member.memberId(), tripId, voteId, requestDto);
		return BaseResponseDto.ok(null);
	}
}
