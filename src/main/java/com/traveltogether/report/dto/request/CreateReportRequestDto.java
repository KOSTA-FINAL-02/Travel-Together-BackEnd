package com.traveltogether.report.dto.request;

import org.springframework.util.StringUtils;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.report.enums.ReportReason;
import com.traveltogether.report.enums.ReportTargetType;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 신고 요청. 후기와 메시지는 target_id만 받고 내용은 서버가 찾는다.
 * trip_id와 content는 AI 비서의 답(ASSISTANT_MESSAGE)에서만 쓰고, 다른 종류에서는 무시한다
 */
public record CreateReportRequestDto(
	@JsonProperty("target_type") @NotNull(message = "신고할 글의 종류가 필요합니다.") ReportTargetType targetType,
	@JsonProperty("target_id") Long targetId,
	@JsonProperty("trip_id") Long tripId,
	@JsonProperty("content") @Size(max = 5000, message = "신고할 내용은 5000자까지 보낼 수 있습니다.") String content,
	@JsonProperty("reason") @NotNull(message = "신고하는 이유를 골라 주세요.") ReportReason reason,
	@JsonProperty("detail") @Size(max = 500, message = "자세한 내용은 500자까지 입력할 수 있습니다.") String detail
) {

	public CreateReportRequestDto {
		detail = StringUtils.hasText(detail) ? detail.strip() : null;
	}

	@AssertTrue(message = "신고할 글의 정보가 올바르지 않습니다.")
	public boolean isTargetValid() {
		return targetType == ReportTargetType.ASSISTANT_MESSAGE
			? tripId != null && StringUtils.hasText(content)
			// 종류가 없는 것은 targetType의 @NotNull이 알린다
			: targetType == null || targetId != null;
	}
}
