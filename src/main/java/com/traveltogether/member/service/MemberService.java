package com.traveltogether.member.service;

import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginKakaoMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberRequestDto;
import com.traveltogether.member.dto.response.GetMemberResponseDto;
import com.traveltogether.member.dto.response.LoginMemberResponseDto;
import com.traveltogether.member.entity.Member;

/** 회원가입, 로그인, 회원 조회 기능 */
public interface MemberService {
	/**
	 * 앱 회원가입
	 * */
	Long signUp(CreateMemberRequestDto request);

	/**
	 * 앱 로그인
	 * */
	LoginMemberResponseDto login(LoginMemberRequestDto request);

	/**
	 * 카카오 로그인. 처음 온 사람은 가입까지 한다
	 */
	LoginMemberResponseDto loginKakao(LoginKakaoMemberRequestDto request);

	/**
	 * 내 정보 조회
	 */
	GetMemberResponseDto getMyInfo(Long memberId);

	/**
	 * 프로필 수정
	 */
	Long updateMember(Long memberId, UpdateMemberRequestDto requestDto);

	/**
	 * 비밀번호 변경
	 */
	Long updatePassword(Long memberId, UpdateMemberPasswordRequestDto requestDto);

	/**
	 * 회원 유효성 검사
	 */
	Member getMember(Long id);
}
