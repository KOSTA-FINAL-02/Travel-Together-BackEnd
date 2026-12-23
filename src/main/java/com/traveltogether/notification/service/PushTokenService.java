package com.traveltogether.notification.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.traveltogether.notification.dto.request.CreatePushTokenRequestDto;
import com.traveltogether.notification.dto.request.DeletePushTokenRequestDto;

public interface PushTokenService {

	/** 이 기기의 토큰 등록. 다른 회원의 토큰이었으면 주인을 바꾼다 */
	void createPushToken(Long memberId, CreatePushTokenRequestDto request);

	/** 이 기기의 토큰 삭제. 본인 토큰이 아니거나 없으면 아무 일도 하지 않는다 */
	void deletePushToken(Long memberId, DeletePushTokenRequestDto request);

	/** 회원의 모든 기기 토큰 삭제 */
	void deletePushTokens(Long memberId);

	/** 더 쓸 수 없는 토큰 삭제. 발송한 뒤 다시 등록됐으면 남긴다 */
	void deleteUnregisteredPushToken(String token, LocalDateTime sentAt);

	/** 회원별 기기 토큰(회원 id -> 토큰 목록). 토큰이 없는 회원은 빠진다 */
	Map<Long, List<String>> getTokens(Collection<Long> memberIds);
}
