package com.traveltogether.member.service;

/** 회원 탈퇴. 여행·정산 서비스가 MemberService를 쓰고 있어, 순환 참조가 나지 않게 따로 둔다 */
public interface MemberWithdrawalService {

	/**
	 * 탈퇴. 정산이 남아 있어도 탈퇴할 수 있다. 방장인 여행은 남은 멤버에게 넘기고, 혼자인 여행은 삭제한다.
	 * 참여 중인 여행에서 나가고 개인정보를 지운다. 채팅·지출·리뷰 같은 기록은 "탈퇴한 회원"으로 남는다
	 */
	void deleteMember(Long memberId);
}
