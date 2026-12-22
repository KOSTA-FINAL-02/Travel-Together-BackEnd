package com.traveltogether.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.traveltogether.global.exception.GlobalExceptionHandler;
import com.traveltogether.member.client.KakaoClient;
import com.traveltogether.member.entity.Member;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.member.service.impl.MemberServiceImpl;

/** 회원 API 테스트. DB 대신 mock 레포지토리를 쓴다 */
class MemberControllerTest {

	private final MemberRepository memberRepository = mock(MemberRepository.class);
	private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
	private MockMvc mockMvc;

	/** 실제 서비스와 예외 처리기를 연결한 MockMvc를 만든다 */
	@BeforeEach
	void setUp() {
		MemberService memberService = new MemberServiceImpl(memberRepository, passwordEncoder,
			new JwtProvider("test-secret-key-must-be-at-least-32-bytes-long!!"), mock(KakaoClient.class));
		mockMvc = MockMvcBuilders.standaloneSetup(new MemberController(memberService))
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

	/** 로그인 성공: 액세스 토큰을 주고 비밀번호는 내려주지 않는다 */
	@Test
	void loginTest() throws Exception {
		saveMember();

		send("/api/v1/members/login", "{\"email\":\"A@test.com\",\"password\":\"password1!\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.nickname").value("여행자"))
			.andExpect(jsonPath("$.data.access_token").isNotEmpty())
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

	/** 가입된 회원 한 명을 mock 레포지토리에 준비한다 */
	private void saveMember() {
		Member member = Member.builder()
			.email("a@test.com")
			.password(passwordEncoder.encode("password1!"))
			.nickname("여행자")
			.build();
		ReflectionTestUtils.setField(member, "id", 1L);
		when(memberRepository.findByEmail("a@test.com")).thenReturn(Optional.of(member));
	}

	/** JSON 본문으로 POST 요청을 보낸다 */
	private ResultActions send(String path, String body) throws Exception {
		return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
	}
}
