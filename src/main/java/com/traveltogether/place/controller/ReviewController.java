package com.traveltogether.place.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.place.dto.request.CreateReviewRequestDto;
import com.traveltogether.place.dto.request.UpdateReviewRequestDto;
import com.traveltogether.place.dto.response.GetReviewResponseDto;
import com.traveltogether.place.service.ReviewService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/places/{place_id}/reviews")
public class ReviewController {
    private final ReviewService reviewService;

    /**
     * 리뷰 생성
     */
    @PostMapping
    public ResponseEntity<BaseResponseDto<Long>> createReview(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("place_id") Long placeId, @Valid @RequestBody CreateReviewRequestDto requestDto){
        Long reviewId = reviewService.createReview(member.memberId(), placeId, requestDto);

        return BaseResponseDto.created(reviewId, "리뷰가 작성되었습니다.");
    }

    /**
     * 장소에 대한 리뷰 조회
     */
    @GetMapping
    public ResponseEntity<BaseResponseDto<List<GetReviewResponseDto>>> getReviews(@PathVariable("place_id") Long placeId){
        return BaseResponseDto.ok(reviewService.getReviews(placeId));
    }


    /**
     * 리뷰 수정 - 장소 상세 페이지
     */
    @PutMapping("/{review_id}")
    public ResponseEntity<BaseResponseDto<GetReviewResponseDto>> updateReviewInDetail(@AuthenticationPrincipal CustomMemberDetails member,  @PathVariable("place_id") Long placeId, @PathVariable("review_id") Long reviewId, @Valid @RequestBody
        UpdateReviewRequestDto requestDto){
        return BaseResponseDto.ok(reviewService.updateReview(member.memberId(), placeId, reviewId, requestDto));
    }

}
