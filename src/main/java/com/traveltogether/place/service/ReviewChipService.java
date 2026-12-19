package com.traveltogether.place.service;

import com.traveltogether.place.dto.response.GetReviewChipsResponseDto;
import java.util.List;

public interface ReviewChipService {
    /**
     * 카테고리별 리뷰 칩 조회
     */
    List<GetReviewChipsResponseDto> getReviewChips(Long categoryId);
}
