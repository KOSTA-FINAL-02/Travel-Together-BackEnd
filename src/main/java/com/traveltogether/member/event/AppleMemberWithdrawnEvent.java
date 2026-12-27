package com.traveltogether.member.event;

/** Apple로 가입한 회원이 탈퇴함. 커밋한 뒤 Apple 계정과의 연결을 끊는다 */
public record AppleMemberWithdrawnEvent(Long memberId, String refreshToken) {
}
