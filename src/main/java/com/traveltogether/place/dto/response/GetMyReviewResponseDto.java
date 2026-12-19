package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Review;
import java.time.LocalDateTime;
import java.util.List;

public record GetMyReviewResponseDto(@JsonProperty("review_id") Long reviewId,
                                     @JsonProperty("place_id") Long placeId,
                                     @JsonProperty("place_name") String placeName,
                                     @JsonProperty("category_id") Long categoryId,
                                     @JsonProperty("category_name") String categoryName,
                                     String content,
                                     @JsonProperty("created_at") LocalDateTime createdAt,
                                     @JsonProperty("updated_at") LocalDateTime updatedAt,
                                     @JsonProperty("review_chips") List<GetReviewResponseDto.ReviewChipSummary> reviewChips) {
    // Entity -> DTO
    public static GetMyReviewResponseDto from(Review review) {
        return new GetMyReviewResponseDto(
            review.getId(),
            review.getPlace().getId(),
            review.getPlace().getPlaceName(),
            review.getPlace().getCategory().getId(),
            review.getPlace().getCategory().getCategoryName(),
            review.getContent(),
            review.getCreatedAt(),
            review.getUpdatedAt(),
            review.getReviewChipSelections().stream()
                .map(selection -> new GetReviewResponseDto.ReviewChipSummary(selection.getReviewChip().getId(),
                                                                             selection.getReviewChip().getCode(), selection.getReviewChip().getLabel()))
                .toList());
    }
}
