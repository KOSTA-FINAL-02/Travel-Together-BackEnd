package com.traveltogether.notification.service.impl;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.notification.dto.request.CreatePushTokenRequestDto;
import com.traveltogether.notification.dto.request.DeletePushTokenRequestDto;
import com.traveltogether.notification.entity.PushToken;
import com.traveltogether.notification.repository.PushTokenRepository;
import com.traveltogether.notification.service.PushTokenService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PushTokenServiceImpl implements PushTokenService {

	private final PushTokenRepository pushTokenRepository;

	@Override
	@Transactional
	public void createPushToken(Long memberId, CreatePushTokenRequestDto request) {
		pushTokenRepository.upsert(memberId, request.token(), LocalDateTime.now());
	}

	@Override
	@Transactional
	public void deletePushToken(Long memberId, DeletePushTokenRequestDto request) {
		pushTokenRepository.deleteByTokenAndMemberId(request.token(), memberId);
	}

	@Override
	@Transactional
	public void deletePushTokens(Long memberId) {
		pushTokenRepository.deleteByMemberId(memberId);
	}

	@Override
	@Transactional
	public void deleteUnregisteredPushToken(String token, LocalDateTime sentAt) {
		pushTokenRepository.deleteUnregistered(token, sentAt);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, List<String>> getTokens(Collection<Long> memberIds) {
		return pushTokenRepository.findByMemberIdIn(memberIds).stream()
			.collect(Collectors.groupingBy(pushToken -> pushToken.getMember().getId(),
				Collectors.mapping(PushToken::getToken, Collectors.toList())));
	}
}
