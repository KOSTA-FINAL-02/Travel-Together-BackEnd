package com.traveltogether.place.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.place.dto.request.UpdateReviewRequestDto;
import com.traveltogether.place.dto.response.GetMyReviewResponseDto;
import com.traveltogether.place.service.ReviewService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reviews")
public class MemberReviewController {
    private final ReviewService reviewService;

    /**
     * 내 리뷰 조회
     * @param member
     */
    @GetMapping("/me")
    public ResponseEntity<BaseResponseDto<List<GetMyReviewResponseDto>>> getMyReviews(@AuthenticationPrincipal CustomMemberDetails member){

        List<GetMyReviewResponseDto> reviews = reviewService.getMyReviews(member.memberId());

        return BaseResponseDto.ok(reviews);
    }

    /**
     * 리뷰 수정 - 마이페이지
     */
    @PutMapping("/{review_id}")
    public ResponseEntity<BaseResponseDto<GetMyReviewResponseDto>> updateMyReview(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("review_id") Long reviewId, @Valid @RequestBody
        UpdateReviewRequestDto requestDto){
        return BaseResponseDto.ok(reviewService.updateMyReview(member.memberId(), reviewId, requestDto));
    }

    /**
     * 리뷰 삭제
     */
    @DeleteMapping("/{review_id}")
    public ResponseEntity<BaseResponseDto<Void>> deleteReview(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("review_id") Long reviewId){
        reviewService.deleteReview(member.memberId(), reviewId);
        return BaseResponseDto.ok(null);
    }

}
