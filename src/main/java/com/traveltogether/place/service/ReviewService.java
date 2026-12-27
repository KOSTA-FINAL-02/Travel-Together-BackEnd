package com.traveltogether.place.service;

import com.traveltogether.place.dto.request.CreateReviewRequestDto;
import com.traveltogether.place.dto.request.UpdateReviewRequestDto;
import com.traveltogether.place.dto.response.GetMyReviewResponseDto;
import com.traveltogether.place.dto.response.GetReviewResponseDto;
import com.traveltogether.place.entity.Review;
import java.util.List;

public interface ReviewService {

    /**
     * 리뷰 작성
     */
    Long createReview(Long memberId, Long placeId, CreateReviewRequestDto requestDto);

    /**
     * 장소에 대한 리뷰 조회
     */
    List<GetReviewResponseDto> getReviews(Long placeId);

    /**
     * id로 리뷰 조회. 없으면 REVIEW_NOT_FOUND
     */
    Review getReview(Long reviewId);

    /**
     * 마이페이지 리뷰 조회
     */
    List<GetMyReviewResponseDto> getMyReviews(Long memberId);

    /**
     * 리뷰 수정 - 상세 페이지
     */
    GetReviewResponseDto updateReview(Long memberId, Long placeId, Long reviewId, UpdateReviewRequestDto requestDto);

    /**
     * 리뷰 수정 - 마이페이지
     */
    GetMyReviewResponseDto updateMyReview(Long memberId, Long reviewId, UpdateReviewRequestDto requestDto);

    /**
     * 리뷰 삭제
     */
    void deleteReview(Long memberId, Long reviewId);
}
