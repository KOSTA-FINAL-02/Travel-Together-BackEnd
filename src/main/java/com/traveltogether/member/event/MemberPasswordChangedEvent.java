package com.traveltogether.member.event;

/** 비밀번호가 바뀌어 모든 기기의 로그인이 풀림. 기기에 딸린 데이터를 가진 도메인이 받아 정리한다 */
public record MemberPasswordChangedEvent(Long memberId) {
}
