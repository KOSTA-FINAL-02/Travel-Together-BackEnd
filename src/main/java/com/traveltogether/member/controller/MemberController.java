package com.traveltogether.member.controller;

import com.traveltogether.global.response.BaseResponseDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.response.LoginMemberResponseDto;
import com.traveltogether.member.service.MemberService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 회원 API: 회원가입, 로그인 */
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

	/** 로그인한 회원의 id를 담는 세션 속성 이름 */
	public static final String LOGIN_MEMBER_ID = "loginMemberId";

	private final MemberService memberService;

	/** 회원가입 후 생성된 회원 id를 반환한다 */
	@PostMapping("/sign-up")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<BaseResponseDto<Long>> signUp(@Valid @RequestBody CreateMemberRequestDto request) {
		Long memberId = memberService.signUp(request);
		return BaseResponseDto.created(memberId ,"회원가입이 완료되었습니다.");
	}

	/** 로그인 후 세션에 회원 id를 저장하고 액세스 토큰을 반환한다 */
	@PostMapping("/login")
	public ResponseEntity<BaseResponseDto<LoginMemberResponseDto>> login(@Valid @RequestBody LoginMemberRequestDto request,
																		 HttpServletRequest servletRequest) {
		LoginMemberResponseDto response = memberService.login(request);
		servletRequest.getSession();
		// 세션 고정 공격을 막기 위해 로그인할 때 세션 id를 새로 발급한다.
		servletRequest.changeSessionId();
		servletRequest.getSession().setAttribute(LOGIN_MEMBER_ID, response.memberId());
		return BaseResponseDto.ok(response);
	}
}
