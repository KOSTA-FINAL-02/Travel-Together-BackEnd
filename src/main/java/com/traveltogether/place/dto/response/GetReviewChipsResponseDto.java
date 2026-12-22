package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.ReviewChip;

public record GetReviewChipsResponseDto(@JsonProperty("review_chip_id") Long reviewChipId,
                                        String code,
                                        String label) {
    // Entity -> Dto
    public static GetReviewChipsResponseDto from(ReviewChip reviewChip){
        return new GetReviewChipsResponseDto(reviewChip.getId(),
                                             reviewChip.getCode(),
                                             reviewChip.getLabel());
    }
}
