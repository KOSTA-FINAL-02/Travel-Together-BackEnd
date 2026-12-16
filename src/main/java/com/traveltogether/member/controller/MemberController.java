package com.traveltogether.member.controller;

import com.traveltogether.global.response.BaseResponseDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.member.dto.request.CreateMemberRequest;
import com.traveltogether.member.dto.request.LoginMemberRequest;
import com.traveltogether.member.dto.response.LoginMemberResponse;
import com.traveltogether.member.service.MemberService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

	/** 로그인한 회원의 id를 담는 세션 속성 이름 */
	public static final String LOGIN_MEMBER_ID = "loginMemberId";

	private final MemberService memberService;

	@PostMapping("/sign-up")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<BaseResponseDto<Void>> createMember(@Valid @RequestBody CreateMemberRequest request) {
		memberService.createMember(request);
		return BaseResponseDto.created("회원가입이 완료되었습니다.");
	}

	@PostMapping("/login")
	public ResponseEntity<BaseResponseDto<LoginMemberResponse>> login(@Valid @RequestBody LoginMemberRequest request,
		HttpServletRequest servletRequest) {
		LoginMemberResponse response = memberService.login(request);
		servletRequest.getSession();
		// 세션 고정 공격을 막기 위해 로그인할 때 세션 id를 새로 발급한다.
		servletRequest.changeSessionId();
		servletRequest.getSession().setAttribute(LOGIN_MEMBER_ID, response.memberId());
		return BaseResponseDto.ok(response);
	}
}
