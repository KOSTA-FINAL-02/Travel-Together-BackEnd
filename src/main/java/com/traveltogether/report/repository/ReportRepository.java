package com.traveltogether.report.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.report.entity.Report;
import com.traveltogether.report.enums.ReportTargetType;

public interface ReportRepository extends JpaRepository<Report, Long> {

	/** 이 회원이 같은 글을 이미 신고했는지 */
	boolean existsByMemberIdAndTargetTypeAndTargetId(Long memberId, ReportTargetType targetType, Long targetId);
}
