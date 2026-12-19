package com.traveltogether.vote.dto.request;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** 투표하기 요청. 고른 항목 id 목록이고, 다시 보내면 이전 선택을 이 목록으로 바꾼다 */
public record CreateVoteChoiceRequestDto(
	@NotEmpty(message = "투표 항목을 선택해 주세요.")
	@JsonProperty("vote_option_ids") List<@NotNull(message = "투표 항목이 비어 있습니다.") Long> voteOptionIds) {
}
