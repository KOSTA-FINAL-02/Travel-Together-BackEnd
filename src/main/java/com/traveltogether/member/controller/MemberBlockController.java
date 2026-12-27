package com.traveltogether.member.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.member.dto.request.CreateMemberBlockRequestDto;
import com.traveltogether.member.dto.response.GetMemberBlockResponseDto;
import com.traveltogether.member.service.MemberBlockService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 회원 차단 API */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/members/me/blocks")
public class MemberBlockController {

	private final MemberBlockService memberBlockService;

	/** 차단. 이미 차단한 회원이어도 성공한다 */
	@PostMapping
	public ResponseEntity<BaseResponseDto<Long>> createMemberBlock(
		@AuthenticationPrincipal CustomMemberDetails member,
		@Valid @RequestBody CreateMemberBlockRequestDto request) {
		memberBlockService.createMemberBlock(member.memberId(), request);
		return BaseResponseDto.created(null, "차단했습니다.");
	}

	/** 내가 차단한 목록 */
	@GetMapping
	public ResponseEntity<BaseResponseDto<List<GetMemberBlockResponseDto>>> getMemberBlocks(
		@AuthenticationPrincipal CustomMemberDetails member) {
		return BaseResponseDto.ok(memberBlockService.getMemberBlocks(member.memberId()));
	}

	/** 차단 해제. 경로의 member_id는 차단당한 회원이다 */
	@DeleteMapping("/{member_id}")
	public ResponseEntity<BaseResponseDto<Void>> deleteMemberBlock(
		@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("member_id") Long blockedMemberId) {
		memberBlockService.deleteMemberBlock(member.memberId(), blockedMemberId);
		return BaseResponseDto.ok(null);
	}
}
