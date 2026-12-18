package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Review;
import java.time.LocalDateTime;
import java.util.List;

public record GetReviewsResponseDto(@JsonProperty("review_id") Long reviewId,
                                    @JsonProperty("member_id") Long memberId,
                                    String nickname,
                                    String content,
                                    @JsonProperty("created_at") LocalDateTime createdAt,
                                    @JsonProperty("review_chips") List<ReviewChipSummary> reviewChips) {

    public record ReviewChipSummary(@JsonProperty("review_chip_id") Long reviewChipId,
                                    String code,
                                    String label) {
    }

    // Entity -> DTO
    public static GetReviewsResponseDto from(Review review) {
        return new GetReviewsResponseDto(
            review.getId(),
            review.getMember().getId(),
            review.getMember().getNickname(),
            review.getContent(),
            review.getCreatedAt(),
            review.getReviewChipSelections().stream()
                .map(selection -> new ReviewChipSummary(selection.getReviewChip().getId(),
                                                        selection.getReviewChip().getCode(), selection.getReviewChip().getLabel()))
                .toList());
    }
}
