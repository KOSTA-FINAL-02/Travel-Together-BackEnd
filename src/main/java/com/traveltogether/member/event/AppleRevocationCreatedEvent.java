package com.traveltogether.member.event;

/** 끊어야 할 Apple 연결이 저장됨. 토큰은 DB에만 두고 번호만 전한다 */
public record AppleRevocationCreatedEvent(Long revocationId) {
}
