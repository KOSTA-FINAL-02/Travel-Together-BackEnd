package com.traveltogether.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.traveltogether.global.exception.GlobalExceptionHandler;
import com.traveltogether.member.client.AppleClient;
import com.traveltogether.member.client.KakaoClient;
import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.dto.response.ReissueTokenResponseDto;
import com.traveltogether.member.entity.Member;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.event.MemberPasswordChangedEvent;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.member.repository.RefreshTokenRepository;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.member.service.MemberWithdrawalService;
import com.traveltogether.member.service.impl.MemberServiceImpl;

/** 회원 API 테스트. DB 대신 mock 레포지토리를 쓴다 */
class MemberControllerTest {

	private final MemberRepository memberRepository = mock(MemberRepository.class);
	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
	private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
	private final JwtProvider jwtProvider = new JwtProvider("test-secret-key-must-be-at-least-32-bytes-long!!");
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private MemberService memberService;
	private MockMvc mockMvc;

	/** 실제 서비스와 예외 처리기를 연결한 MockMvc를 만든다 */
	@BeforeEach
	void setUp() {
		memberService = new MemberServiceImpl(memberRepository, passwordEncoder, jwtProvider,
			mock(KakaoClient.class), mock(AppleClient.class), refreshTokenRepository, eventPublisher);
		mockMvc = MockMvcBuilders.standaloneSetup(new MemberController(memberService, mock(MemberWithdrawalService.class)))
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	/** 가입 성공: 이메일은 소문자로, 비밀번호는 암호화해 저장한다 */
	@Test
	void createMemberTest() throws Exception {
		send("/api/v1/members/sign-up", "{\"email\":\"A@test.com\",\"password\":\"password1!\",\"nickname\":\"여행자\"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.code").value(20100));

		ArgumentCaptor<Member> captor = ArgumentCaptor.forClass(Member.class);
		verify(memberRepository).saveAndFlush(captor.capture());
		assertThat(captor.getValue().getEmail()).isEqualTo("a@test.com");
		assertThat(passwordEncoder.matches("password1!", captor.getValue().getPassword())).isTrue();
	}

	/** 이미 가입된 이메일이면 409 */
	@Test
	void createMemberDuplicateEmailTest() throws Exception {
		when(memberRepository.existsByEmail("a@test.com")).thenReturn(true);

		send("/api/v1/members/sign-up", "{\"email\":\"a@test.com\",\"password\":\"password1!\",\"nickname\":\"여행자\"}")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));
	}

	/** 입력값이나 JSON 형식이 잘못되면 400이고 저장하지 않는다 */
	@Test
	void createMemberInvalidRequestTest() throws Exception {
		send("/api/v1/members/sign-up", "{\"email\":\"wrong\",\"password\":\"short\",\"nickname\":\"\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));
		send("/api/v1/members/sign-up", "{")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));
		verify(memberRepository, org.mockito.Mockito.never()).saveAndFlush(any());
	}

	/** 소문자 변환 후 컬럼 길이를 넘는 이메일은 400 */
	@Test
	void createMemberTooLongNormalizedEmailTest() throws Exception {
		// 254자라 입력 검증은 통과하지만, U+0130은 소문자로 바꾸면 두 글자가 되어 255자가 된다.
		String label = "a".repeat(63);
		String email = Character.toString(0x0130) + "a".repeat(63)
			+ "@" + label + "." + label + "." + "a".repeat(57) + ".com";
		assertThat(email).hasSize(254);
		assertThat(email.toLowerCase(Locale.ROOT)).hasSize(255);

		String body = """
			{"email":"%s","password":"password1!","nickname":"여행자"}""".formatted(email);
		send("/api/v1/members/sign-up", body)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));
		verify(memberRepository, org.mockito.Mockito.never()).existsByEmail(any());
		verify(memberRepository, org.mockito.Mockito.never()).saveAndFlush(any());
	}

	/** 지원하지 않는 메서드는 405, Content-Type은 415 */
	@Test
	void unsupportedRequestTest() throws Exception {
		mockMvc.perform(get("/api/v1/members/login"))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(header().string("Allow", "POST"))
			.andExpect(jsonPath("$.code").value(40500))
			.andExpect(jsonPath("$.data").doesNotExist());
		mockMvc.perform(post("/api/v1/members/login").contentType(MediaType.TEXT_PLAIN).content("x"))
			.andExpect(status().isUnsupportedMediaType())
			.andExpect(jsonPath("$.code").value(41500))
			.andExpect(jsonPath("$.data").doesNotExist());
	}

	/** 로그인 성공: 두 토큰을 주고 비밀번호는 내려주지 않는다 */
	@Test
	void loginTest() throws Exception {
		saveMember();
		when(refreshTokenRepository.create(1L)).thenReturn("refresh");

		send("/api/v1/members/login", "{\"email\":\"A@test.com\",\"password\":\"password1!\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.nickname").value("여행자"))
			.andExpect(jsonPath("$.data.access_token").isNotEmpty())
			.andExpect(jsonPath("$.data.refresh_token").value("refresh"))
			.andExpect(jsonPath("$.data.password").doesNotExist());
	}

	/** 비밀번호가 틀리거나 없는 이메일이면 같은 401 응답 */
	@Test
	void loginFailTest() throws Exception {
		saveMember();

		send("/api/v1/members/login", "{\"email\":\"a@test.com\",\"password\":\"wrong-password\"}")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
		send("/api/v1/members/login", "{\"email\":\"no@test.com\",\"password\":\"password1!\"}")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
	}

	/** 비밀번호를 확인하는 사이 비밀번호가 바뀌었으면 401이고 토큰을 만들지 않는다 */
	@Test
	void loginPasswordChangedTest() throws Exception {
		saveMember();
		when(memberRepository.findPasswordByIdForUpdate(1L)).thenReturn(Optional.of("changed"));

		send("/api/v1/members/login", "{\"email\":\"a@test.com\",\"password\":\"password1!\"}")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40100));
		verify(refreshTokenRepository, never()).create(any());
	}

	/** 재발급: 쓴 토큰의 회원에게 두 토큰을 새로 준다 */
	@Test
	void reissueTokenTest() throws Exception {
		Member member = saveMember();
		when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
		when(refreshTokenRepository.consume("old")).thenReturn(Optional.of(1L));
		when(refreshTokenRepository.create(1L)).thenReturn("new");

		String body = send("/api/v1/members/reissue", "{\"refresh_token\":\"old\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.refresh_token").value("new"))
			.andReturn().getResponse().getContentAsString();

		String accessToken = body.replaceAll(".*\"access_token\":\"([^\"]+)\".*", "$1");
		assertThat(jwtProvider.parseAccessToken(accessToken).memberId()).isEqualTo(1L);
	}

	/** 무효인 토큰이거나 탈퇴한 회원이면 401(40103)이고 새 토큰을 만들지 않는다. 값이 없으면 400 */
	@Test
	void reissueTokenFailTest() throws Exception {
		when(refreshTokenRepository.consume("deleted-member")).thenReturn(Optional.of(9L));

		for (String token : new String[] {"wrong", "deleted-member"}) {
			send("/api/v1/members/reissue", "{\"refresh_token\":\"" + token + "\"}")
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(40103));
		}
		send("/api/v1/members/reissue", "{}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40000));
		verify(refreshTokenRepository, never()).create(any());
	}

	/** 로그아웃은 보낸 토큰을 버리고, 이미 무효인 토큰이어도 성공한다 */
	@Test
	void logoutTest() throws Exception {
		send("/api/v1/members/logout", "{\"refresh_token\":\"old\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(20000));
		verify(refreshTokenRepository).consume("old");
	}

	/** 비밀번호를 바꾸면 모든 기기의 리프레시 토큰을 지운 뒤 지금 기기에 새 토큰을 준다 */
	@Test
	void updatePasswordTest() {
		Member member = saveMember();
		when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
		when(refreshTokenRepository.create(1L)).thenReturn("new");

		ReissueTokenResponseDto tokens = memberService.updatePassword(1L,
			new UpdateMemberPasswordRequestDto("password1!", "password2!"));

		assertThat(passwordEncoder.matches("password2!", member.getPassword())).isTrue();
		assertThat(tokens.refreshToken()).isEqualTo("new");
		assertThat(jwtProvider.parseAccessToken(tokens.accessToken()).memberId()).isEqualTo(1L);
		// 순서가 바뀌면 방금 만든 토큰까지 지워진다
		InOrder inOrder = inOrder(refreshTokenRepository);
		inOrder.verify(refreshTokenRepository).deleteAll(1L);
		inOrder.verify(refreshTokenRepository).create(1L);
		verify(eventPublisher).publishEvent(new MemberPasswordChangedEvent(1L));
	}

	/** 계좌를 삭제하면 이름·은행·계좌번호만 지운다 */
	@Test
	void deleteAccountTest() {
		Member member = saveMember();
		member.update(null, "홍길동", "004", "1234567890");
		when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

		memberService.deleteAccount(1L);

		assertThat(member.getMemberName()).isNull();
		assertThat(member.getBankCode()).isNull();
		assertThat(member.getAccountNum()).isNull();
		assertThat(member.getNickname()).isEqualTo("여행자");
		assertThat(member.getEmail()).isEqualTo("a@test.com");
	}

	/** 탈퇴와 겹친 로그인이 남긴 리프레시 토큰으로는 재발급하지 않고, 토큰은 버린다 */
	@Test
	void reissueWithdrawnMemberTest() throws Exception {
		Member member = saveMember();
		member.withdraw();
		when(refreshTokenRepository.consume("left")).thenReturn(Optional.of(1L));
		when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

		send("/api/v1/members/reissue", "{\"refresh_token\":\"left\"}")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40103));

		verify(refreshTokenRepository).consume("left");
		verify(refreshTokenRepository, never()).create(any());
	}

	/** 가입된 회원 한 명을 mock 레포지토리에 준비한다 */
	private Member saveMember() {
		Member member = Member.builder()
			.email("a@test.com")
			.password(passwordEncoder.encode("password1!"))
			.nickname("여행자")
			.build();
		ReflectionTestUtils.setField(member, "id", 1L);
		when(memberRepository.findByEmail("a@test.com")).thenReturn(Optional.of(member));
		when(memberRepository.findPasswordByIdForUpdate(1L)).thenReturn(Optional.of(member.getPassword()));
		return member;
	}

	/** JSON 본문으로 POST 요청을 보낸다 */
	private ResultActions send(String path, String body) throws Exception {
		return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
	}
}
