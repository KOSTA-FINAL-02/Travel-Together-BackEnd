package com.traveltogether.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.exception.GlobalExceptionHandler;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.client.AppleClient;
import com.traveltogether.member.client.KakaoClient;
import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.member.repository.RefreshTokenRepository;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.member.service.MemberWithdrawalService;
import com.traveltogether.member.service.impl.MemberServiceImpl;

/** 카카오 로그인 API 테스트. DB와 카카오 호출은 mock을 쓴다 */
class KakaoLoginTest {

	private static final Long KAKAO_ID = 12345L;

	private final MemberRepository memberRepository = mock(MemberRepository.class);
	private final KakaoClient kakaoClient = mock(KakaoClient.class);
	private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
	private final JwtProvider jwtProvider = new JwtProvider("test-secret-key-must-be-at-least-32-bytes-long!!");
	private final MemberService memberService =
		new MemberServiceImpl(memberRepository, new BCryptPasswordEncoder(), jwtProvider, kakaoClient, mock(AppleClient.class),
			refreshTokenRepository, mock(ApplicationEventPublisher.class));
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new MemberController(memberService, mock(MemberWithdrawalService.class)))
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
		when(kakaoClient.fetchKakaoId("token")).thenReturn(KAKAO_ID);
		when(refreshTokenRepository.create(1L)).thenReturn("refresh");
		when(memberRepository.saveAndFlush(any())).thenAnswer(invocation -> {
			Member member = invocation.getArgument(0);
			ReflectionTestUtils.setField(member, "id", 1L);
			return member;
		});
	}

	/** 처음이면 이메일·비밀번호 없이 가입시키고, 발급한 토큰은 다시 읽을 수 있다 */
	@Test
	void loginKakaoNewMemberTest() throws Exception {
		when(kakaoClient.fetchNickname("token")).thenReturn("지민");

		String body = login("token")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.member_id").value(1))
			.andExpect(jsonPath("$.data.nickname").value("지민"))
			.andExpect(jsonPath("$.data.refresh_token").value("refresh"))
			.andReturn().getResponse().getContentAsString();

		Member saved = savedMember();
		assertThat(saved.getKakaoId()).isEqualTo(KAKAO_ID);
		assertThat(saved.getEmail()).isNull();
		assertThat(saved.getPassword()).isNull();

		String accessToken = body.replaceAll(".*\"access_token\":\"([^\"]+)\".*", "$1");
		assertThat(jwtProvider.parseAccessToken(accessToken).memberId()).isEqualTo(1L);
		assertThat(jwtProvider.parseAccessToken(accessToken).email()).isNull();
	}

	/** 이미 가입한 회원이면 새로 저장하지 않고, 카카오 닉네임이 달라도 우리 닉네임을 바꾸지 않는다 */
	@Test
	void loginKakaoExistingMemberTest() throws Exception {
		when(memberRepository.findByKakaoId(KAKAO_ID)).thenReturn(Optional.of(member()));
		when(kakaoClient.fetchNickname("token")).thenReturn("바뀐이름");

		login("token")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.member_id").value(7))
			.andExpect(jsonPath("$.data.nickname").value("지민"));

		verify(memberRepository, never()).saveAndFlush(any());
	}

	/** 카카오를 기다리는 동안 DB 연결을 잡지 않도록, 카카오 호출이 모두 끝난 뒤 DB를 조회한다 */
	@Test
	void loginKakaoCallOrderTest() throws Exception {
		login("token").andExpect(status().isOk());

		InOrder order = inOrder(kakaoClient, memberRepository);
		order.verify(kakaoClient).fetchKakaoId("token");
		order.verify(kakaoClient).fetchNickname("token");
		order.verify(memberRepository).findByKakaoId(KAKAO_ID);
	}

	/** 닉네임을 받지 못하면 기본 닉네임 */
	@Test
	void loginKakaoWithoutNicknameTest() throws Exception {
		login("token").andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("여행자"));
	}

	/** 부적절한 닉네임이면 로그인을 막지 않고 기본 닉네임을 쓴다 */
	@Test
	void loginKakaoWithProfanityNicknameTest() throws Exception {
		when(kakaoClient.fetchNickname("token")).thenReturn("시발");

		login("token").andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("여행자"));
	}

	/** 20자가 넘는 닉네임은 이모지를 깨지 않고 20자로 자른다 */
	@Test
	void loginKakaoLongNicknameTest() throws Exception {
		when(kakaoClient.fetchNickname("token")).thenReturn("가".repeat(19) + "😀😀");

		login("token").andExpect(status().isOk());

		assertThat(savedMember().getNickname()).isEqualTo("가".repeat(19) + "😀");
	}

	/** 첫 로그인이 동시에 들어와 UNIQUE에 걸리면 먼저 저장된 회원으로 로그인시킨다 */
	@Test
	void loginKakaoConcurrentTest() throws Exception {
		when(memberRepository.findByKakaoId(KAKAO_ID))
			.thenReturn(Optional.empty())
			.thenReturn(Optional.of(member()));
		doThrow(new DataIntegrityViolationException("duplicate")).when(memberRepository).saveAndFlush(any());

		login("token").andExpect(status().isOk()).andExpect(jsonPath("$.data.member_id").value(7));
	}

	/** 잘못된 토큰은 401, 카카오 장애는 502이고 가입시키지 않는다 */
	@Test
	void loginKakaoFailTest() throws Exception {
		when(kakaoClient.fetchKakaoId("wrong")).thenThrow(new CustomException(ErrorCode.INVALID_KAKAO_TOKEN));
		when(kakaoClient.fetchKakaoId("down")).thenThrow(new CustomException(ErrorCode.EXTERNAL_API_ERROR));

		login("wrong").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40102));
		login("down").andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value(50200));
		verify(memberRepository, never()).saveAndFlush(any());
	}

	/** 토큰이 비었거나 공백이 섞이면 400이고 카카오를 부르지 않는다 */
	@Test
	void loginKakaoInvalidRequestTest() throws Exception {
		login("").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40000));
		login("a b").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40000));
		verify(kakaoClient, never()).fetchKakaoId(any());
	}

	/** 카카오 회원은 비밀번호가 없어, 어떤 값을 보내도 비밀번호 변경이 거절된다 */
	@Test
	void updatePasswordKakaoMemberTest() {
		Member member = member();
		when(memberRepository.findById(7L)).thenReturn(Optional.of(member));

		assertThatThrownBy(() -> memberService.updatePassword(7L,
			new UpdateMemberPasswordRequestDto("anything1!", "password1!")))
			.isInstanceOfSatisfying(CustomException.class,
				exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.WRONG_PASSWORD));
		assertThat(member.getPassword()).isNull();
		verify(refreshTokenRepository, never()).deleteAll(any());
	}

	private Member savedMember() {
		ArgumentCaptor<Member> captor = ArgumentCaptor.forClass(Member.class);
		verify(memberRepository).saveAndFlush(captor.capture());
		return captor.getValue();
	}

	/** 카카오로 이미 가입한 7번 회원 */
	private Member member() {
		Member member = Member.builder().kakaoId(KAKAO_ID).nickname("지민").build();
		ReflectionTestUtils.setField(member, "id", 7L);
		return member;
	}

	private ResultActions login(String accessToken) throws Exception {
		return mockMvc.perform(post("/api/v1/members/login/kakao")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"access_token\":\"" + accessToken + "\"}"));
	}
}
