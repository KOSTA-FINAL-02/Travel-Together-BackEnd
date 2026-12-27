package com.traveltogether.member.service;

import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginAppleMemberRequestDto;
import com.traveltogether.member.dto.request.LoginKakaoMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.LogoutMemberRequestDto;
import com.traveltogether.member.dto.request.ReissueTokenRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberRequestDto;
import com.traveltogether.member.dto.response.GetMemberResponseDto;
import com.traveltogether.member.dto.response.LoginMemberResponseDto;
import com.traveltogether.member.dto.response.ReissueTokenResponseDto;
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
	 * Apple 로그인. 처음 온 사람은 가입까지 한다
	 */
	LoginMemberResponseDto loginApple(LoginAppleMemberRequestDto request);

	/**
	 * 리프레시 토큰으로 두 토큰을 새로 발급한다. 쓴 리프레시 토큰은 다시 쓸 수 없다
	 */
	ReissueTokenResponseDto reissueToken(ReissueTokenRequestDto request);

	/**
	 * 로그아웃. 보낸 리프레시 토큰만 무효로 만든다. 이미 무효인 토큰이어도 성공이다
	 */
	void logout(LogoutMemberRequestDto request);

	/**
	 * 내 정보 조회
	 */
	GetMemberResponseDto getMyInfo(Long memberId);

	/**
	 * 프로필 수정
	 */
	Long updateMember(Long memberId, UpdateMemberRequestDto requestDto);

	/**
	 * 정산 계좌 삭제. 등록한 계좌가 없어도 성공이다
	 */
	void deleteAccount(Long memberId);

	/**
	 * 비밀번호 변경. 모든 기기의 리프레시 토큰을 무효로 만들고, 지금 기기가 쓸 두 토큰을 새로 발급한다
	 */
	ReissueTokenResponseDto updatePassword(Long memberId, UpdateMemberPasswordRequestDto requestDto);

	/**
	 * 회원 행을 트랜잭션이 끝날 때까지 잠그고 탈퇴하지 않았는지 확인한다. 없거나 탈퇴했으면 false.
	 * 탈퇴와 겹치면 안 되는 쓰기(여행 참여·나가기 등)는 다른 조회보다 먼저 부른다
	 */
	boolean lockMember(Long memberId);

	/**
	 * 회원 유효성 검사
	 */
	Member getMember(Long id);
}
