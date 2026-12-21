package com.traveltogether.course.dto.request;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.course.enums.CourseSection;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 여러 일차에 장소를 구간을 정해 한 번에 추가하는 요청. AI 비서가 제안한 일정을 등록할 때 쓴다.
 * 일차마다 배열 순서대로 그 구간 끝에 넣는다.
 */
public record CreateCoursePlanRequestDto(
        @NotEmpty @Size(max = 31) List<@NotNull @Valid Day> days
) {

    public record Day(
            @JsonProperty("course_id") @NotNull Long courseId,
            // 사용자가 카드에서 확인한 날짜. 날짜를 정하지 않은 여행이면 null
            LocalDate date,
            @NotEmpty @Size(max = 10) List<@NotNull @Valid Place> places
    ) {
    }

    public record Place(
            @JsonProperty("place_id") @NotNull Long placeId,
            @NotNull CourseSection section
    ) {
    }
}