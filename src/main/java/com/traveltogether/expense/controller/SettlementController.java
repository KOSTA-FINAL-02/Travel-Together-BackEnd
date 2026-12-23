package com.traveltogether.expense.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.expense.dto.request.UpdateSettlementRequestDto;
import com.traveltogether.expense.dto.response.GetSettlementResponseDto;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 정산 API: 내 정산 목록 조회, 정산 완료·되돌리기 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}")
public class SettlementController {

	private final SettlementService settlementService;

	/**
	 * 내 정산 목록 조회(상대별 순액과 정산 내역)
	 * 회원 id는 토큰에서 꺼내고, 여행 멤버가 아니면 FORBIDDEN이다. 정산이 없으면 빈 목록이다
	 */
	@GetMapping("/settlements")
	public ResponseEntity<BaseResponseDto<List<GetSettlementResponseDto>>> getSettlements(
		@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId) {

		return BaseResponseDto.ok(settlementService.getSettlements(member.memberId(), tripId));
	}

	/**
	 * 상대(member_id)와의 정산 완료 또는 되돌리기
	 * 요청자 id는 토큰에서 꺼낸다. 내가 받을 행만 바꾸며 받을 행이 없으면 FORBIDDEN이고(상대가 나갔으면 양방향 완료), 상대와의 정산이 없으면 SETTLEMENT_NOT_FOUND다
	 */
	@PatchMapping("/settlements/{member_id}")
	public ResponseEntity<BaseResponseDto<Void>> updateSettlement(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @PathVariable("member_id") Long targetMemberId,
		@Valid @RequestBody UpdateSettlementRequestDto requestDto) {

		settlementService.updateSettlement(member.memberId(), tripId, targetMemberId, requestDto.completed());
		return BaseResponseDto.ok(null);
	}
}
