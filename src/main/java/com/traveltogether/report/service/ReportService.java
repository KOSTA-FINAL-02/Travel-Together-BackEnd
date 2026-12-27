package com.traveltogether.report.service;

import com.traveltogether.report.dto.request.CreateReportRequestDto;

public interface ReportService {

	/**
	 * 후기·메시지·AI 비서의 답을 신고하고 신고 id를 반환한다.
	 * 내 글이나 SYSTEM 메시지면 INVALID_INPUT, 글이 없으면 REVIEW_NOT_FOUND·MESSAGE_NOT_FOUND,
	 * 메시지나 AI 대화가 있는 여행의 현재 멤버가 아니면 FORBIDDEN, 같은 글을 다시 신고하면 ALREADY_REPORTED
	 */
	Long createReport(Long memberId, CreateReportRequestDto request);
}
