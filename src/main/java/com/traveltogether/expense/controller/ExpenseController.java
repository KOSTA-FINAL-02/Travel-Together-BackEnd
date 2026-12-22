package com.traveltogether.expense.controller;

import java.time.LocalDate;
import java.util.List;

import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.UpdateBudgetRequestDto;
import com.traveltogether.expense.dto.request.UpdateExpenseRequestDto;
import com.traveltogether.expense.dto.response.GetExpenseResponseDto;
import com.traveltogether.expense.dto.response.GetExpenseSummaryResponseDto;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 지출 API: 지출 등록·조회·수정·삭제와 정산 내역 저장, 여행 멤버 본인의 예산 입력·수정, 본인 지출 요약 조회 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}")
public class ExpenseController {
	/** 예산 처리를 맡는 서비스 */
	private final ExpenseService expenseService;

	/**
	 * 지출 등록 및 정산 내역 저장
	 * 결제자는 토큰의 회원이다. 멤버별 부담액 목록을 그대로 저장하며 자동 분배하지 않는다. 응답은 등록된 지출 id다
	 */
	@PostMapping("/expenses")
	public ResponseEntity<BaseResponseDto<Long>> createExpense(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @Valid @RequestBody CreateExpenseRequestDto requestDto) {

		return BaseResponseDto.created(expenseService.createExpense(member.memberId(), tripId, requestDto),
			"지출이 등록되었습니다.");
	}

	/**
	 * 여행 지출 내역 목록 조회(지출별 인원 분배 포함)
	 * date(yyyy-MM-dd)를 주면 그날 지출만, 생략하면 전체를 조회한다. 여행 멤버만 볼 수 있고 결과가 없으면 빈 목록이다
	 */
	@GetMapping("/expenses")
	public ResponseEntity<BaseResponseDto<List<GetExpenseResponseDto>>> getExpenses(
		@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId,
		@RequestParam(name = "date", required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate date) {

		return BaseResponseDto.ok(expenseService.getExpenses(member.memberId(), tripId, date));
	}

	/**
	 * 내 지출 요약 조회(내가 쓴 돈, 나의 총 예산, 예산 대비 사용 비율)
	 * 본인 기준 요약이다. 다른 멤버의 값은 볼 수 없다. 회원 id는 토큰에서 꺼내고, 여행 멤버가 아니면 FORBIDDEN이다.
	 * GET /expenses/{expense_id} 조회는 없어서 "summary"가 경로 변수로 해석될 일이 없다
	 */
	@GetMapping("/expenses/summary")
	public ResponseEntity<BaseResponseDto<GetExpenseSummaryResponseDto>> getExpenseSummary(
		@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId) {

		return BaseResponseDto.ok(expenseService.getExpenseSummary(member.memberId(), tripId));
	}

	/**
	 * 지출 수정 및 정산 내역 재저장
	 * 여행이 시작된 이후에도 수정은 가능하다. 결제자 본인만 수정할 수 있다
	 */
	@PatchMapping("/expenses/{expense_id}")
	public ResponseEntity<BaseResponseDto<Long>> updateExpense(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @PathVariable("expense_id") Long expenseId,
		@Valid @RequestBody UpdateExpenseRequestDto requestDto) {

		return BaseResponseDto.ok(expenseService.updateExpense(member.memberId(), tripId, expenseId, requestDto));
	}

	/**
	 * 지출 삭제
	 * 결제자 본인만 삭제할 수 있다. 정산은 여행이 끝난 뒤에 하므로 시작일 제한은 없다
	 */
	@DeleteMapping("/expenses/{expense_id}")
	public ResponseEntity<BaseResponseDto<Void>> deleteExpense(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("trip_id") Long tripId, @PathVariable("expense_id") Long expenseId) {

		expenseService.deleteExpense(member.memberId(), tripId, expenseId);
		return BaseResponseDto.ok(null);
	}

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
