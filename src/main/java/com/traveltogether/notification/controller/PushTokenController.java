package com.traveltogether.notification.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.notification.dto.request.CreatePushTokenRequestDto;
import com.traveltogether.notification.dto.request.DeletePushTokenRequestDto;
import com.traveltogether.notification.service.PushTokenService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/push-tokens")
public class PushTokenController {

	private final PushTokenService pushTokenService;

	/** 이 기기의 푸시 토큰 등록. 로그인한 뒤와 비밀번호를 바꾼 뒤에 부른다. 여러 번 불러도 된다 */
	@PostMapping
	public ResponseEntity<BaseResponseDto<Void>> createPushToken(@AuthenticationPrincipal CustomMemberDetails member,
		@Valid @RequestBody CreatePushTokenRequestDto request) {
		pushTokenService.createPushToken(member.memberId(), request);
		return BaseResponseDto.ok(null);
	}

	/** 이 기기의 푸시 토큰 삭제. 로그아웃하기 직전에 부른다 */
	@DeleteMapping
	public ResponseEntity<BaseResponseDto<Void>> deletePushToken(@AuthenticationPrincipal CustomMemberDetails member,
		@Valid @RequestBody DeletePushTokenRequestDto request) {
		pushTokenService.deletePushToken(member.memberId(), request);
		return BaseResponseDto.ok(null);
	}
}
