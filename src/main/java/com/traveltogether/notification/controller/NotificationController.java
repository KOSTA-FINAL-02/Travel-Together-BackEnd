package com.traveltogether.notification.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.notification.dto.request.ReadNotificationsRequestDto;
import com.traveltogether.notification.dto.response.GetNotificationResponseDto;
import com.traveltogether.notification.service.NotificationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications")
public class NotificationController {

	private final NotificationService notificationService;

	/** 내 알림 목록. 최신순이고, 받은 개수가 size보다 적으면 더 오래된 알림이 없다 */
	@GetMapping
	public ResponseEntity<BaseResponseDto<List<GetNotificationResponseDto>>> getNotifications(
		@AuthenticationPrincipal CustomMemberDetails member,
		@RequestParam(value = "before_id", required = false) Long beforeId,
		@RequestParam(value = "size", defaultValue = "30") int size) {
		return BaseResponseDto.ok(notificationService.getNotifications(member.memberId(), beforeId, size));
	}

	/** 알림 읽음 처리 */
	@PatchMapping("/{notification_id}/read")
	public ResponseEntity<BaseResponseDto<Void>> readNotification(@AuthenticationPrincipal CustomMemberDetails member,
		@PathVariable("notification_id") Long notificationId) {
		notificationService.readNotification(member.memberId(), notificationId);
		return BaseResponseDto.ok(null);
	}

	/** 한 여행의 같은 종류 알림을 모두 읽음 처리. 앱이 투표·지출·정산 화면을 열 때 부른다 */
	@PatchMapping("/read")
	public ResponseEntity<BaseResponseDto<Void>> readNotifications(@AuthenticationPrincipal CustomMemberDetails member,
		@Valid @RequestBody ReadNotificationsRequestDto requestDto) {
		notificationService.readNotifications(member.memberId(), requestDto);
		return BaseResponseDto.ok(null);
	}
}
