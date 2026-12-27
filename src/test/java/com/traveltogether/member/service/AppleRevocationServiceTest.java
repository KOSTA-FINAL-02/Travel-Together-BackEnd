package com.traveltogether.member.service;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.traveltogether.member.client.AppleClient;
import com.traveltogether.member.entity.AppleRevocation;
import com.traveltogether.member.repository.AppleRevocationRepository;
import com.traveltogether.member.service.impl.AppleRevocationServiceImpl;

/** Apple 연결 끊기 재시도 테스트. DB와 Apple 호출은 mock을 쓴다 */
class AppleRevocationServiceTest {

	private final AppleRevocationRepository appleRevocationRepository = mock(AppleRevocationRepository.class);
	private final AppleClient appleClient = mock(AppleClient.class);
	private final AppleRevocationService appleRevocationService = new AppleRevocationServiceImpl(
		appleRevocationRepository, appleClient, mock(ApplicationEventPublisher.class));

	/** 하나가 실패해도 나머지를 끊고, 실패한 것만 남긴다 */
	@Test
	void retryRevocationsTest() {
		when(appleRevocationRepository.findAll()).thenReturn(List.of(revocation(1L, "fail"), revocation(2L, "ok")));
		doThrow(new IllegalStateException("down")).when(appleClient).revokeToken("fail");

		appleRevocationService.retryRevocations();

		verify(appleRevocationRepository, never()).deleteRevocation(1L);
		verify(appleRevocationRepository).deleteRevocation(2L);
	}

	private AppleRevocation revocation(Long id, String refreshToken) {
		AppleRevocation revocation = AppleRevocation.builder().refreshToken(refreshToken).build();
		ReflectionTestUtils.setField(revocation, "id", id);
		return revocation;
	}
}
