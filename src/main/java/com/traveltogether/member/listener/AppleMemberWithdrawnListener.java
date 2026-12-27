package com.traveltogether.member.listener;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.global.config.AsyncConfig;
import com.traveltogether.member.client.AppleClient;
import com.traveltogether.member.event.AppleMemberWithdrawnEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 탈퇴한 회원의 Apple 연결을 끊는다. 커밋 뒤 푸시와 같은 스레드 풀에서 해, Apple 장애가 탈퇴를 막지 않게 한다 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppleMemberWithdrawnListener {

	private final AppleClient appleClient;

	// ponytail: 실패하면 다시 시도하지 않는다. 이미 토큰을 지웠으므로 회원이 기기의 Apple 계정 설정에서 직접 끊어야 한다.
	@Async(AsyncConfig.PUSH_EXECUTOR)
	@TransactionalEventListener
	public void revokeToken(AppleMemberWithdrawnEvent event) {
		try {
			appleClient.revokeToken(event.refreshToken());
		} catch (RuntimeException exception) {
			log.error("Apple token was not revoked: member={}", event.memberId(), exception);
		}
	}
}
