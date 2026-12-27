package com.traveltogether.member.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.member.entity.Member;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.member.repository.RefreshTokenRepository;
import com.traveltogether.member.service.AppleRevocationService;
import com.traveltogether.member.service.MemberBlockService;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.member.service.MemberWithdrawalService;
import com.traveltogether.notification.service.PushTokenService;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

/** MemberWithdrawalService 구현체 */
@Service
@RequiredArgsConstructor
public class MemberWithdrawalServiceImpl implements MemberWithdrawalService {

	private final MemberService memberService;
	private final MemberRepository memberRepository;
	private final RefreshTokenRepository refreshTokenRepository;
	private final TripMemberService tripMemberService;
	private final PushTokenService pushTokenService;
	private final MemberBlockService memberBlockService;
	private final AppleRevocationService appleRevocationService;

	@Override
	@Transactional
	public void deleteMember(Long memberId) {
		// 진행 중인 로그인·재발급이 끝난 뒤에 토큰을 지우도록 회원 행을 먼저 잠근다
		memberRepository.findPasswordByIdForUpdate(memberId);
		Member member = memberService.getMember(memberId);

		tripMemberService.deleteAllTripMembers(memberId);
		pushTokenService.deletePushTokens(memberId);
		memberBlockService.deleteMemberBlocks(memberId);
		if (member.getAppleRefreshToken() != null) {
			// withdraw()가 토큰을 지우므로 먼저 옮겨 둔다. 연결을 끊지 못해도 다시 시도할 수 있다
			appleRevocationService.createRevocation(member.getAppleRefreshToken());
		}
		member.withdraw();
		// Redis가 실패하면 탈퇴도 되돌아간다
		refreshTokenRepository.deleteAll(memberId);
	}
}
