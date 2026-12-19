package com.traveltogether.course.dto.request;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 일차에 장소 추가 요청. 배열 순서대로 그 일차 DINNER 끝에 넣는다.
 * 한 곳만 담을 때도 한 개짜리 배열로 보내고, 한 번에 최대 10곳까지 보낼 수 있다.
 */
public record CreateCoursePlacesRequestDto(
	@JsonProperty("place_ids") @NotEmpty @Size(max = 10) List<@NotNull Long> placeIds
) {
}
