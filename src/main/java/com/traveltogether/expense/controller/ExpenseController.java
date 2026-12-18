package com.traveltogether.expense.controller;

import com.traveltogether.expense.dto.request.UpdateBudgetRequestDto;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}")
public class ExpenseController {
	private final ExpenseService expenseService;

	/**
	 * 여행 본인 예산 입력·수정
	 */
	@PatchMapping("/budget")
	public ResponseEntity<BaseResponseDto<Integer>> updateBudget(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @Valid @RequestBody UpdateBudgetRequestDto requestDto) {

		return BaseResponseDto.ok(expenseService.updateBudget(member.memberId(), tripId, requestDto.budget()));
	}
}
