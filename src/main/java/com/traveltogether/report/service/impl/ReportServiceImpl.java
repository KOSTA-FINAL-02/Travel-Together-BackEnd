package com.traveltogether.report.service.impl;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.chat.entity.Message;
import com.traveltogether.chat.service.ChatService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.place.entity.Review;
import com.traveltogether.place.service.ReviewService;
import com.traveltogether.report.dto.request.CreateReportRequestDto;
import com.traveltogether.report.entity.Report;
import com.traveltogether.report.enums.ReportTargetType;
import com.traveltogether.report.repository.ReportRepository;
import com.traveltogether.report.service.ReportService;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** ReportService 구현체 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

	private final ReportRepository reportRepository;
	private final MemberService memberService;
	private final ReviewService reviewService;
	private final ChatService chatService;
	private final TripMemberService tripMemberService;

	@Override
	@Transactional
	public Long createReport(Long memberId, CreateReportRequestDto request) {
		Report.ReportBuilder builder = Report.builder()
			.member(memberService.getMember(memberId))
			.targetType(request.targetType())
			.reason(request.reason())
			.detail(request.detail());

		if (request.targetType() == ReportTargetType.ASSISTANT_MESSAGE) {
			tripMemberService.getActiveTripMember(request.tripId(), memberId);
			return save(builder.content(request.content()).build());
		}

		Target target = findTarget(memberId, request);
		// 작성자가 없는 글은 SYSTEM 메시지다
		if (target.author() == null || target.author().getId().equals(memberId)) {
			throw new CustomException(ErrorCode.INVALID_INPUT);
		}
		if (reportRepository.existsByMemberIdAndTargetTypeAndTargetId(memberId, request.targetType(),
			request.targetId())) {
			throw new CustomException(ErrorCode.ALREADY_REPORTED);
		}
		return save(builder.reportedMember(target.author())
			.targetId(request.targetId())
			.content(target.content())
			.build());
	}

	/** 신고할 글을 찾는다. 메시지는 그 여행방을 볼 수 있는 멤버인지도 확인한다 */
	private Target findTarget(Long memberId, CreateReportRequestDto request) {
		if (request.targetType() == ReportTargetType.REVIEW) {
			Review review = reviewService.getReview(request.targetId());
			return new Target(review.getMember(), review.getContent());
		}
		Message message = chatService.getMessage(request.targetId());
		tripMemberService.getActiveTripMember(message.getTrip().getId(), memberId);
		return new Target(message.getMember(), message.getContent());
	}

	private Long save(Report report) {
		try {
			reportRepository.saveAndFlush(report);
		} catch (DataIntegrityViolationException exception) {
			// 같은 신고가 동시에 들어오면 UNIQUE 제약에 걸린다
			throw new CustomException(ErrorCode.ALREADY_REPORTED);
		}
		// 운영자가 로그에서 새 신고를 알아차리는 데 쓴다. 글 내용과 회원 정보는 남기지 않는다
		log.warn("[REPORT] id={} type={} reason={}", report.getId(), report.getTargetType(), report.getReason());
		return report.getId();
	}

	private record Target(Member author, String content) {
	}
}
