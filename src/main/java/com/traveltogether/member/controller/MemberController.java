package com.traveltogether.member.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberRequestDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginAppleMemberRequestDto;
import com.traveltogether.member.dto.request.LoginKakaoMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.LogoutMemberRequestDto;
import com.traveltogether.member.dto.request.ReissueTokenRequestDto;
import com.traveltogether.member.dto.response.GetMemberResponseDto;
import com.traveltogether.member.dto.response.LoginMemberResponseDto;
import com.traveltogether.member.dto.response.ReissueTokenResponseDto;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.member.service.MemberWithdrawalService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 회원 API: 회원가입, 로그인, 카카오·Apple 로그인, 토큰 재발급, 로그아웃, 탈퇴 */
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
public class MemberController {

	/** 회원가입·로그인 처리를 맡는 서비스 */
	private final MemberService memberService;

	/** 회원 탈퇴를 맡는 서비스 */
	private final MemberWithdrawalService memberWithdrawalService;

	/** 회원가입 후 생성된 회원 id를 반환한다 */
	@PostMapping("/sign-up")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<BaseResponseDto<Long>> signUp(@Valid @RequestBody CreateMemberRequestDto request) {
		Long memberId = memberService.signUp(request);
		return BaseResponseDto.created(memberId ,"회원가입이 완료되었습니다.");
	}

	/**
	 * 내 정보 조회
	 */
	@GetMapping("/me")
	public ResponseEntity<BaseResponseDto<GetMemberResponseDto>> getMyInfo(@AuthenticationPrincipal
		CustomMemberDetails member){
		return BaseResponseDto.ok(memberService.getMyInfo(member.memberId()));
	}

	/**
	 * 프로필 수정
	 */
	@PatchMapping("/me")
	public ResponseEntity<BaseResponseDto<Long>> updateMember(@AuthenticationPrincipal
		CustomMemberDetails member, @Valid @RequestBody UpdateMemberRequestDto requestDto){
		Long memberId = memberService.updateMember(member.memberId(), requestDto);
		return BaseResponseDto.ok(memberId);
	}

	/**
	 * 비밀번호 변경. 지금 기기가 이어서 쓸 두 토큰을 새로 반환한다
	 */
	@PatchMapping("/me/password")
	public ResponseEntity<BaseResponseDto<ReissueTokenResponseDto>> updatePassword(@AuthenticationPrincipal
		CustomMemberDetails member, @Valid @RequestBody UpdateMemberPasswordRequestDto requestDto){
		return BaseResponseDto.ok(memberService.updatePassword(member.memberId(), requestDto));
	}

	/** 정산 계좌 삭제 */
	@DeleteMapping("/me/account")
	public ResponseEntity<BaseResponseDto<Void>> deleteAccount(@AuthenticationPrincipal CustomMemberDetails member) {
		memberService.deleteAccount(member.memberId());
		return BaseResponseDto.ok(null);
	}

	/** 회원 탈퇴 */
	@DeleteMapping("/me")
	public ResponseEntity<BaseResponseDto<Void>> deleteMember(@AuthenticationPrincipal CustomMemberDetails member) {
		memberWithdrawalService.deleteMember(member.memberId());
		return BaseResponseDto.ok(null);
	}

	/** 로그인 후 액세스 토큰과 리프레시 토큰을 반환한다 */
	@PostMapping("/login")
	public ResponseEntity<BaseResponseDto<LoginMemberResponseDto>> login(
		@Valid @RequestBody LoginMemberRequestDto request) {
		return BaseResponseDto.ok(memberService.login(request));
	}

	/** 카카오 토큰으로 로그인한 뒤 액세스 토큰과 리프레시 토큰을 반환한다. 처음이면 가입도 함께 한다 */
	@PostMapping("/login/kakao")
	public ResponseEntity<BaseResponseDto<LoginMemberResponseDto>> loginKakao(
		@Valid @RequestBody LoginKakaoMemberRequestDto request) {
		return BaseResponseDto.ok(memberService.loginKakao(request));
	}

	/** Apple 인증 코드로 로그인한 뒤 액세스 토큰과 리프레시 토큰을 반환한다. 처음이면 가입도 함께 한다 */
	@PostMapping("/login/apple")
	public ResponseEntity<BaseResponseDto<LoginMemberResponseDto>> loginApple(
		@Valid @RequestBody LoginAppleMemberRequestDto request) {
		return BaseResponseDto.ok(memberService.loginApple(request));
	}

	/** 리프레시 토큰으로 두 토큰을 새로 받는다. 액세스 토큰이 만료돼도 부를 수 있다 */
	@PostMapping("/reissue")
	public ResponseEntity<BaseResponseDto<ReissueTokenResponseDto>> reissueToken(
		@Valid @RequestBody ReissueTokenRequestDto request) {
		return BaseResponseDto.ok(memberService.reissueToken(request));
	}

	/** 로그아웃. 액세스 토큰이 만료돼도 부를 수 있다 */
	@PostMapping("/logout")
	public ResponseEntity<BaseResponseDto<Void>> logout(@Valid @RequestBody LogoutMemberRequestDto request) {
		memberService.logout(request);
		return BaseResponseDto.ok(null);
	}
}
