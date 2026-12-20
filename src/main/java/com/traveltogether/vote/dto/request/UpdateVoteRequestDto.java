package com.traveltogether.vote.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 투표 수정 요청. 제목과 설명만 바꿀 수 있다. 설명을 비우면 null로 저장한다 */
public record UpdateVoteRequestDto(
	@NotBlank(message = "투표 제목을 입력해 주세요.")
	@Size(max = 50, message = "투표 제목은 50자 이내로 입력해 주세요.")
	@JsonProperty("title") String title,

	@Size(max = 255, message = "투표 설명은 255자 이내로 입력해 주세요.")
	@JsonProperty("description") String description) {
}
