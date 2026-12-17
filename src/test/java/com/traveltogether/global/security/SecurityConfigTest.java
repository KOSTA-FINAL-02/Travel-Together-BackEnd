package com.traveltogether.global.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.traveltogether.member.service.JwtProvider;
import com.traveltogether.trip.controller.TripController;
import com.traveltogether.trip.service.TripService;

import jakarta.servlet.Filter;

/** 인가 설정 테스트. 토큰이 필요한 여행 생성 API로 확인한다 */
@WebMvcTest(TripController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=test-secret-key-must-be-at-least-32-bytes-long!!")
class SecurityConfigTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private JwtProvider jwtProvider;

	@MockitoBean
	private TripService tripService;

	private MockMvc mockMvc;

	/** Security 필터를 끼운 MockMvc를 만든다 */
	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context)
			.addFilters(context.getBean("springSecurityFilterChain", Filter.class))
			.build();
	}

	/** 토큰이 없으면 401 */
	@Test
	void requestWithoutTokenTest() throws Exception {
		createTrip(null)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40101));
	}

	/** 잘못된 토큰이면 401 */
	@Test
	void requestWithInvalidTokenTest() throws Exception {
		createTrip("Bearer wrong-token")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40101));
	}

	/** 정상 토큰이면 토큰의 회원 id로 여행을 만든다 */
	@Test
	void requestWithTokenTest() throws Exception {
		when(tripService.createTrip(any(), eq(7L))).thenReturn(3L);

		createTrip("Bearer " + jwtProvider.createAccessToken(7L))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data").value(3));
	}

	/** Bearer 스킴은 대소문자를 구분하지 않는다 */
	@Test
	void requestWithLowerCaseSchemeTest() throws Exception {
		when(tripService.createTrip(any(), eq(7L))).thenReturn(3L);

		createTrip("bearer " + jwtProvider.createAccessToken(7L))
			.andExpect(status().isCreated());
	}

	/** Authorization 헤더를 선택해 여행 생성 요청을 보낸다 */
	private ResultActions createTrip(String authorization) throws Exception {
		var request = post("/api/v1/trips")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"trip_name\":\"부산\",\"duration\":2,\"region_id\":1}");
		if (authorization != null) {
			request.header("Authorization", authorization);
		}
		return mockMvc.perform(request);
	}
}
