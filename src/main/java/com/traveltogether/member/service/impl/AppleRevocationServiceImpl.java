package com.traveltogether.member.service.impl;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.member.client.AppleClient;
import com.traveltogether.member.entity.AppleRevocation;
import com.traveltogether.member.event.AppleRevocationCreatedEvent;
import com.traveltogether.member.repository.AppleRevocationRepository;
import com.traveltogether.member.service.AppleRevocationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * AppleRevocationService 구현체.
 * Apple의 응답을 기다리는 동안 DB 연결을 잡지 않도록 끊는 메서드에는 트랜잭션을 걸지 않는다
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppleRevocationServiceImpl implements AppleRevocationService {

	private final AppleRevocationRepository appleRevocationRepository;
	private final AppleClient appleClient;
	private final ApplicationEventPublisher eventPublisher;

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void createRevocation(String refreshToken) {
		AppleRevocation revocation = appleRevocationRepository.save(
			AppleRevocation.builder().refreshToken(refreshToken).build());
		eventPublisher.publishEvent(new AppleRevocationCreatedEvent(revocation.getId()));
	}

	@Override
	public void revoke(Long revocationId) {
		appleRevocationRepository.findById(revocationId).ifPresent(this::revoke);
	}

	@Override
	public void retryRevocations() {
		appleRevocationRepository.findAll().forEach(this::revoke);
	}

	/** 하나가 실패해도 나머지를 계속하도록 예외를 던지지 않는다. 이미 끊긴 토큰도 Apple이 성공으로 답하므로 두 번 해도 된다 */
	private void revoke(AppleRevocation revocation) {
		try {
			appleClient.revokeToken(revocation.getRefreshToken());
			appleRevocationRepository.deleteRevocation(revocation.getId());
		} catch (RuntimeException exception) {
			log.error("Apple token was not revoked, will retry: revocation={}", revocation.getId(), exception);
		}
	}
}
