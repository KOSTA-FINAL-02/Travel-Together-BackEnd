package com.traveltogether.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.ReissueTokenRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.dto.response.ReissueTokenResponseDto;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.member.repository.RefreshTokenRepository;

/** 비밀번호 변경과 로그인·재발급이 겹칠 때의 테스트. 로컬 PostgreSQL, Redis와 .env가 필요하며, 넣은 데이터는 지운다 */
@SpringBootTest(properties = "ingest.auto-collect.enabled=false")
class RefreshTokenConcurrencyTest {

	private static final String PASSWORD = "password1!";

	@Autowired
	private MemberService memberService;
	@Autowired
	private MemberRepository memberRepository;
	@MockitoSpyBean
	private RefreshTokenRepository refreshTokenRepository;

	private final String email = UUID.randomUUID() + "@test.com";
	private Long memberId;

	@BeforeEach
	void setUp() {
		memberId = memberService.signUp(new CreateMemberRequestDto(email, PASSWORD, "여행자"));
	}

	@AfterEach
	void tearDown() {
		refreshTokenRepository.deleteAll(memberId);
		memberRepository.deleteById(memberId);
	}

	/** 재발급이 새 토큰을 저장하기 직전에 비밀번호를 바꿔도, 재발급받은 토큰은 무효가 된다 */
	@Test
	void updatePasswordDuringReissueTest() throws Exception {
		String oldToken = login();

		assertTokenRevoked(() -> memberService.reissueToken(new ReissueTokenRequestDto(oldToken)).refreshToken());
	}

	/** 로그인이 새 토큰을 저장하기 직전에 비밀번호를 바꿔도, 그 로그인의 토큰은 무효가 된다 */
	@Test
	void updatePasswordDuringLoginTest() throws Exception {
		assertTokenRevoked(this::login);
	}

	/** issue가 토큰을 저장하기 직전에 멈춘 동안 비밀번호를 바꾼 뒤, issue의 토큰은 무효이고 변경한 기기의 토큰만 유효한지 본다 */
	private void assertTokenRevoked(Supplier<String> issue) throws Exception {
		CountDownLatch paused = new CountDownLatch(1);
		CountDownLatch resume = new CountDownLatch(1);
		AtomicBoolean isFirst = new AtomicBoolean(true);
		doAnswer(invocation -> {
			if (isFirst.getAndSet(false)) {
				paused.countDown();
				resume.await(10, TimeUnit.SECONDS);
			}
			return invocation.callRealMethod();
		}).when(refreshTokenRepository).create(any());

		CompletableFuture<String> issued = CompletableFuture.supplyAsync(issue);
		assertThat(paused.await(10, TimeUnit.SECONDS)).isTrue();
		CompletableFuture<ReissueTokenResponseDto> changed = CompletableFuture.supplyAsync(() ->
			memberService.updatePassword(memberId, new UpdateMemberPasswordRequestDto(PASSWORD, "password2!")));
		try {
			// 발급이 끝날 때까지 비밀번호 변경은 기다린다
			assertThatThrownBy(() -> changed.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
		} finally {
			resume.countDown();
		}

		String issuedToken = issued.get(10, TimeUnit.SECONDS);
		String changedToken = changed.get(10, TimeUnit.SECONDS).refreshToken();
		assertThat(refreshTokenRepository.consume(issuedToken)).isEmpty();
		assertThat(refreshTokenRepository.consume(changedToken)).contains(memberId);
	}

	private String login() {
		return memberService.login(new LoginMemberRequestDto(email, PASSWORD)).refreshToken();
	}
}
