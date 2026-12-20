package com.traveltogether.vote.dto.request;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.vote.enums.VoteType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 투표 생성 요청.
 * PROS_CONS는 항목을 서버가 찬성·반대로 만들어 options를 보지 않는다.
 * PLACE는 항목마다 place_id가, FREE는 항목마다 content가 있어야 하고 둘 다 항목이 2개 이상이어야 한다.
 * end_at이 없으면 만든 때부터 7일 뒤에 마감한다
 */
public record CreateVoteRequestDto(
	@NotBlank(message = "투표 제목을 입력해 주세요.")
	@Size(max = 50, message = "투표 제목은 50자 이내로 입력해 주세요.")
	@JsonProperty("title") String title,

	@NotNull(message = "투표 종류를 선택해 주세요.")
	@JsonProperty("vote_type") VoteType voteType,

	@Size(max = 255, message = "투표 설명은 255자 이내로 입력해 주세요.")
	@JsonProperty("description") String description,

	@JsonProperty("place_id") Long placeId,

	@JsonProperty("end_at") LocalDateTime endAt,

	@NotNull(message = "복수 선택 여부를 입력해 주세요.")
	@JsonProperty("allow_multiple") Boolean allowMultiple,

	@Size(max = 20, message = "투표 항목은 20개까지 만들 수 있습니다.")
	@JsonProperty("options") List<@Valid @NotNull(message = "투표 항목이 비어 있습니다.") VoteOptionRequest> options) {

	/** 투표 항목. PLACE는 place_id를, FREE는 content를 쓴다 */
	public record VoteOptionRequest(
		@Size(max = 100, message = "투표 항목은 100자 이내로 입력해 주세요.")
		@JsonProperty("content") String content,

		@JsonProperty("place_id") Long placeId) {
	}
}
