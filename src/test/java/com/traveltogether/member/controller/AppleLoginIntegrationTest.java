package com.traveltogether.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.client.AppleClient;
import com.traveltogether.member.client.AppleClient.AppleAccount;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.member.repository.RefreshTokenRepository;
import com.traveltogether.member.service.AppleRevocationService;
import com.traveltogether.member.service.MemberWithdrawalService;

import jakarta.servlet.Filter;

/** Apple 로그인과 탈퇴 테스트. Apple 호출만 mock이다. 로컬 PostgreSQL·Redis와 .env가 필요하고, 끝나면 만든 회원을 지운다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class AppleLoginIntegrationTest {

	private final String appleId = "test-" + UUID.randomUUID();
	private final String firstToken = "refresh-1-" + appleId;

	@MockitoBean
	private AppleClient appleClient;
	@MockitoSpyBean
	private RefreshTokenRepository refreshTokenRepository;
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private MemberWithdrawalService memberWithdrawalService;
	@Autowired
	private AppleRevocationService appleRevocationService;
	@Autowired
	private JdbcTemplate jdbcTemplate;
	@Autowired
	private WebApplicationContext context;
	private MockMvc mockMvc;
	private Long memberId;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context)
			.addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
		when(appleClient.fetchAccount("first")).thenReturn(new AppleAccount(appleId, firstToken));
		when(appleClient.fetchAccount("second")).thenReturn(new AppleAccount(appleId, "refresh-2"));
	}

	@AfterEach
	void tearDown() {
		// 커밋하므로 직접 지운다. 탈퇴한 회원은 apple_id가 없어 번호로 지운다
		jdbcTemplate.update("DELETE FROM member WHERE member_id = ? OR apple_id = ?", memberId, appleId);
		jdbcTemplate.update("DELETE FROM apple_revocation WHERE refresh_token = ?", firstToken);
	}

	/** 처음이면 이메일 없이 가입하고, 다시 로그인하면 같은 회원이며 이름이 없어도 닉네임을 유지한다 */
	@Test
	void loginAppleTest() throws Exception {
		login("first", "이지민").andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("이지민"));
		Member member = memberRepository.findByAppleId(appleId).orElseThrow();
		assertThat(member.getEmail()).isNull();
		assertThat(member.getAppleRefreshToken()).isEqualTo(firstToken);
		assertThat(member.isWithdrawn()).isFalse();

		login("second", null).andExpect(status().isOk())
			.andExpect(jsonPath("$.data.member_id").value(member.getId()))
			.andExpect(jsonPath("$.data.nickname").value("이지민"));
		assertThat(memberRepository.findByAppleId(appleId).orElseThrow().getAppleRefreshToken())
			.isEqualTo("refresh-2");
	}

	/** 이름이 없으면 기본 닉네임 */
	@Test
	void loginAppleWithoutNameTest() throws Exception {
		login("first", null).andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("여행자"));
	}

	/** 잘못된 코드는 401(40104), 형식이 틀리면 400이고 가입시키지 않는다 */
	@Test
	void loginAppleFailTest() throws Exception {
		when(appleClient.fetchAccount("wrong")).thenThrow(new CustomException(ErrorCode.INVALID_APPLE_CODE));

		login("wrong", null).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40104));
		login("a b", null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40000));
		verify(appleClient, never()).fetchAccount("a b");
		assertThat(memberRepository.findByAppleId(appleId)).isEmpty();
	}

	/** 탈퇴하면 Apple 연결을 끊고 값을 지우며, 받은 토큰을 더 쓸 수 없다. 같은 계정으로 새로 가입할 수 있다 */
	@Test
	void deleteAppleMemberTest() throws Exception {
		String token = loginAndGetToken();
		mockMvc.perform(get("/api/v1/members/me").header("Authorization", token)).andExpect(status().isOk());

		mockMvc.perform(delete("/api/v1/members/me").header("Authorization", token)).andExpect(status().isOk());

		verify(appleClient, timeout(3000)).revokeToken(firstToken);
		await().atMost(Duration.ofSeconds(3)).until(() -> findRevocationIds().isEmpty());
		Member member = memberRepository.findById(memberId).orElseThrow();
		assertThat(member.isWithdrawn()).isTrue();
		assertThat(member.getAppleId()).isNull();
		assertThat(member.getAppleRefreshToken()).isNull();
		mockMvc.perform(get("/api/v1/members/me").header("Authorization", token))
			.andExpect(status().isUnauthorized());

		login("second", null).andExpect(status().isOk());
		assertThat(memberRepository.findByAppleId(appleId).orElseThrow().getId()).isNotEqualTo(memberId);
	}

	/** Apple이 응답하지 않아도 탈퇴는 되고, 토큰을 남겨 두었다가 다시 시도해 성공하면 지운다 */
	@Test
	void deleteAppleMemberWhenAppleFailsTest() throws Exception {
		doThrow(new IllegalStateException("down")).when(appleClient).revokeToken(any());
		String token = loginAndGetToken();

		mockMvc.perform(delete("/api/v1/members/me").header("Authorization", token)).andExpect(status().isOk());

		verify(appleClient, timeout(3000)).revokeToken(firstToken);
		assertThat(memberRepository.findById(memberId).orElseThrow().isWithdrawn()).isTrue();
		List<Long> revocationIds = findRevocationIds();
		assertThat(revocationIds).hasSize(1);

		doNothing().when(appleClient).revokeToken(any());
		appleRevocationService.revoke(revocationIds.getFirst());
		verify(appleClient, times(2)).revokeToken(firstToken);
		assertThat(findRevocationIds()).isEmpty();
	}

	/** 탈퇴가 되돌아가면 Apple 연결도 끊지 않는다 */
	@Test
	void deleteAppleMemberRollbackTest() throws Exception {
		loginAndGetToken();
		doThrow(new RedisConnectionFailureException("down")).when(refreshTokenRepository).deleteAll(memberId);

		assertThatThrownBy(() -> memberWithdrawalService.deleteMember(memberId))
			.isInstanceOf(RedisConnectionFailureException.class);

		assertThat(memberRepository.findByAppleId(appleId).orElseThrow().getAppleRefreshToken())
			.isEqualTo(firstToken);
		assertThat(findRevocationIds()).isEmpty();
		verify(appleClient, never()).revokeToken(any());
	}

	private List<Long> findRevocationIds() {
		return jdbcTemplate.queryForList("SELECT apple_revocation_id FROM apple_revocation WHERE refresh_token = ?",
			Long.class, firstToken);
	}

	private String loginAndGetToken() throws Exception {
		String body = login("first", "이지민").andReturn().getResponse().getContentAsString();
		memberId = memberRepository.findByAppleId(appleId).orElseThrow().getId();
		return "Bearer " + body.replaceAll(".*\"access_token\":\"([^\"]+)\".*", "$1");
	}

	private ResultActions login(String code, String name) throws Exception {
		String nameField = name == null ? "" : ",\"name\":\"" + name + "\"";
		return mockMvc.perform(post("/api/v1/members/login/apple")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"authorization_code\":\"" + code + "\"" + nameField + "}"));
	}
}
