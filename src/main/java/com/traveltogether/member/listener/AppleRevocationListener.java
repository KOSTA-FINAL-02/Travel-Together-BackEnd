package com.traveltogether.member.listener;

import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.global.config.AsyncConfig;
import com.traveltogether.member.event.AppleRevocationCreatedEvent;
import com.traveltogether.member.service.AppleRevocationService;

import lombok.RequiredArgsConstructor;

/**
 * 탈퇴한 회원의 Apple 연결을 끊는다. 커밋 뒤 푸시와 같은 스레드 풀에서 해, Apple 장애가 탈퇴를 막지 않게 한다.
 * 실패하거나 대기열이 차서 버려져도 DB에 남아 있으므로 한 시간마다 다시 시도한다
 */
@Component
@RequiredArgsConstructor
public class AppleRevocationListener {

	private static final long RETRY_INTERVAL_MS = 60 * 60 * 1000;
	private static final long FIRST_RETRY_DELAY_MS = 10 * 60 * 1000;

	private final AppleRevocationService appleRevocationService;

	@Async(AsyncConfig.PUSH_EXECUTOR)
	@TransactionalEventListener
	public void revoke(AppleRevocationCreatedEvent event) {
		appleRevocationService.revoke(event.revocationId());
	}

	@Async(AsyncConfig.PUSH_EXECUTOR)
	@Scheduled(initialDelay = FIRST_RETRY_DELAY_MS, fixedDelay = RETRY_INTERVAL_MS)
	public void retryRevocations() {
		appleRevocationService.retryRevocations();
	}
}
