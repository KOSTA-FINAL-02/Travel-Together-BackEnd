package com.traveltogether.place.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.place.dto.response.GetMyReviewResponseDto;
import com.traveltogether.place.service.ReviewService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

}
