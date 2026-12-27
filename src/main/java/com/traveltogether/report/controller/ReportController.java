package com.traveltogether.report.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.report.dto.request.CreateReportRequestDto;
import com.traveltogether.report.service.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 신고 API */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reports")
public class ReportController {

	private final ReportService reportService;

	/** 후기·메시지·AI 비서의 답 신고 */
	@PostMapping
	public ResponseEntity<BaseResponseDto<Long>> createReport(@AuthenticationPrincipal CustomMemberDetails member,
		@Valid @RequestBody CreateReportRequestDto request) {
		return BaseResponseDto.created(reportService.createReport(member.memberId(), request), "신고를 접수했습니다.");
	}
}
