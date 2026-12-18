package com.traveltogether.place.service;

import com.traveltogether.place.dto.request.CreateReviewRequestDto;
import com.traveltogether.place.dto.response.GetReviewsResponseDto;
import java.util.List;

public interface ReviewService {

    /**
     * 리뷰 작성
     */
    Long createReview(Long memberId, Long placeId, CreateReviewRequestDto requestDto);

    /**
     * 장소에 대한 리뷰 조회
     */
    List<GetReviewsResponseDto> getReviews(Long placeId);
}
