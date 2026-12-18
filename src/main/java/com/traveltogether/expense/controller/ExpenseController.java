package com.traveltogether.expense.controller;

import com.traveltogether.expense.dto.request.UpdateBudgetRequestDto;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 지출 API: 여행 멤버 본인의 예산 입력·수정 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}")
public class ExpenseController {
	/** 예산 처리를 맡는 서비스 */
	private final ExpenseService expenseService;

	/**
	 * 여행 본인 예산 조회
	 * 회원 id는 토큰에서 꺼내므로 본인 예산만 볼 수 있다. 입력한 적이 없으면 0이다
	 */
	@GetMapping("/budget")
	public ResponseEntity<BaseResponseDto<Integer>> getBudget(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId) {

		return BaseResponseDto.ok(expenseService.getBudget(member.memberId(), tripId));
	}

	/**
	 * 여행 본인 예산 입력·수정
	 * 회원 id는 요청 본문이 아니라 토큰에서 꺼내므로 본인 예산만 바꿀 수 있다. 응답은 저장된 예산이다
	 */
	@PatchMapping("/budget")
	public ResponseEntity<BaseResponseDto<Integer>> updateBudget(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @Valid @RequestBody UpdateBudgetRequestDto requestDto) {

		return BaseResponseDto.ok(expenseService.updateBudget(member.memberId(), tripId, requestDto.budget().intValueExact()));
	}
}
