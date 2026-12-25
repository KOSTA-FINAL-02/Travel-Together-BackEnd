package com.traveltogether.expense.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.traveltogether.expense.dto.response.GetExpenseResponseDto;
import com.traveltogether.expense.dto.response.GetExpenseResponseDto.SplitResponseDto;
import com.traveltogether.expense.dto.response.GetExpenseSummaryResponseDto;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.global.exception.GlobalExceptionHandler;
import com.traveltogether.global.security.CustomMemberDetails;

/** 지출·예산 API 테스트. 서비스는 mock이고, 로그인한 회원은 1번이다 */
class ExpenseControllerTest {

	private final ExpenseService expenseService = mock(ExpenseService.class);
	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ExpenseController(expenseService))
		.setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
		.setControllerAdvice(new GlobalExceptionHandler())
		.build();

	@BeforeEach
	void login() {
		SecurityContextHolder.getContext().setAuthentication(
			new UsernamePasswordAuthenticationToken(new CustomMemberDetails(1L, "a@test.com"), null, List.of()));
	}

	@AfterEach
	void logout() {
		SecurityContextHolder.clearContext();
	}

	/** 등록하면 201과 20100 코드, 지출 id를 돌려준다 */
	@Test
	void createExpenseTest() throws Exception {
		when(expenseService.createExpense(eq(1L), eq(10L), any())).thenReturn(7L);

		mockMvc.perform(post("/api/v1/trips/10/expenses")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"라면\",\"amount\":3000,\"date\":\"2026-12-14\","
					+ "\"split_with_user_id\":[{\"member_id\":2,\"amount\":3000}]}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(20100))
			.andExpect(jsonPath("$.data").value(7));
	}

	/** 본문이 검증에 걸리면 400이고 서비스를 부르지 않는다 */
	@Test
	void invalidRequestTest() throws Exception {
		mockMvc.perform(post("/api/v1/trips/10/expenses").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));
		mockMvc.perform(patch("/api/v1/trips/10/budget")
				.contentType(MediaType.APPLICATION_JSON).content("{\"budget\":-1}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000))
			.andExpect(jsonPath("$.message").value("예산은 0 이상이어야 합니다."));

		verifyNoInteractions(expenseService);
	}

	/** date는 yyyy-MM-dd로 받고, 생략하면 null을 넘긴다. 목록은 snake_case로 내려준다 */
	@Test
	void getExpensesTest() throws Exception {
		LocalDate date = LocalDate.of(2026, 12, 14);
		when(expenseService.getExpenses(1L, 10L, date)).thenReturn(List.of(new GetExpenseResponseDto(
			7L, 1L, "나", "라면", 3000, date, 5L, List.of(new SplitResponseDto(2L, "상대", 1500, null)))));

		mockMvc.perform(get("/api/v1/trips/10/expenses").param("date", "2026-12-14"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(20000))
			.andExpect(jsonPath("$.data[0].expense_id").value(7))
			.andExpect(jsonPath("$.data[0].payer_id").value(1))
			.andExpect(jsonPath("$.data[0].payer_nickname").value("나"))
			.andExpect(jsonPath("$.data[0].date").value("2026-12-14"))
			.andExpect(jsonPath("$.data[0].course_place_id").value(5))
			.andExpect(jsonPath("$.data[0].splits[0].member_id").value(2))
			.andExpect(jsonPath("$.data[0].splits[0].amount").value(1500));

		mockMvc.perform(get("/api/v1/trips/10/expenses")).andExpect(status().isOk());
		verify(expenseService).getExpenses(1L, 10L, null);
	}

	/** date 형식이 틀리면 400이고 서비스를 부르지 않는다 */
	@Test
	void getExpensesInvalidDateTest() throws Exception {
		mockMvc.perform(get("/api/v1/trips/10/expenses").param("date", "20261214"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));

		verifyNoInteractions(expenseService);
	}

	/** 요약은 snake_case로 내려준다 */
	@Test
	void getExpenseSummaryTest() throws Exception {
		when(expenseService.getExpenseSummary(1L, 10L))
			.thenReturn(new GetExpenseSummaryResponseDto(15000L, 100000, 15L));

		mockMvc.perform(get("/api/v1/trips/10/expenses/summary"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.spent_amount").value(15000))
			.andExpect(jsonPath("$.data.budget").value(100000))
			.andExpect(jsonPath("$.data.usage_rate").value(15));
	}

	/** 토큰의 회원과 경로의 여행·지출로 삭제한다 */
	@Test
	void deleteExpenseTest() throws Exception {
		mockMvc.perform(delete("/api/v1/trips/10/expenses/7"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(20000));

		verify(expenseService).deleteExpense(1L, 10L, 7L);
	}

	/** 본인 예산을 조회하고 수정한다 */
	@Test
	void budgetTest() throws Exception {
		when(expenseService.getBudget(1L, 10L)).thenReturn(0);
		when(expenseService.updateBudget(1L, 10L, 30000)).thenReturn(30000);

		mockMvc.perform(get("/api/v1/trips/10/budget"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data").value(0));
		mockMvc.perform(patch("/api/v1/trips/10/budget")
				.contentType(MediaType.APPLICATION_JSON).content("{\"budget\":30000}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data").value(30000));
	}
}
