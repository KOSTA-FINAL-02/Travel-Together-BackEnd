package com.traveltogether.expense.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.traveltogether.expense.dto.response.GetSettlementResponseDto;
import com.traveltogether.expense.enums.SettlementDirection;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.exception.GlobalExceptionHandler;
import com.traveltogether.global.security.CustomMemberDetails;

/** 정산 API 테스트. 서비스는 mock이고, 로그인한 회원은 1번이다 */
class SettlementControllerTest {

	private final SettlementService settlementService = mock(SettlementService.class);
	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new SettlementController(settlementService))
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

	/** 토큰의 회원과 경로의 여행으로 조회해 snake_case 목록을 돌려준다 */
	@Test
	void getSettlementsTest() throws Exception {
		when(settlementService.getSettlements(1L, 10L)).thenReturn(List.of(new GetSettlementResponseDto(
			2L, "상대", SettlementDirection.SEND, 5000L, false, "김상대", "090", "123456", List.of())));

		mockMvc.perform(get("/api/v1/trips/10/settlements"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(20000))
			.andExpect(jsonPath("$.data[0].member_id").value(2))
			.andExpect(jsonPath("$.data[0].direction").value("SEND"))
			.andExpect(jsonPath("$.data[0].amount").value(5000))
			.andExpect(jsonPath("$.data[0].member_name").value("김상대"))
			.andExpect(jsonPath("$.data[0].bank_code").value("090"))
			.andExpect(jsonPath("$.data[0].account_num").value("123456"));
	}

	/** 토큰의 회원과 경로의 상대로 완료 여부를 서비스에 넘긴다 */
	@Test
	void updateSettlementTest() throws Exception {
		mockMvc.perform(patch("/api/v1/trips/10/settlements/2")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"completed\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(20000));

		verify(settlementService).updateSettlement(1L, 10L, 2L, false);
	}

	/** completed가 없으면 400이고 서비스를 부르지 않는다 */
	@Test
	void updateSettlementInvalidTest() throws Exception {
		mockMvc.perform(patch("/api/v1/trips/10/settlements/2")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));

		verifyNoInteractions(settlementService);
	}
}
