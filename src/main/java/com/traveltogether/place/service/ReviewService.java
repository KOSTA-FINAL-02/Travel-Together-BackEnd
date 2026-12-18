package com.traveltogether.place.service;

import com.traveltogether.place.dto.request.CreateReviewRequestDto;

public interface ReviewService {

    /**
     * 리뷰 작성
     */
    Long createReview(Long memberId, Long placeId, CreateReviewRequestDto requestDto);

}
