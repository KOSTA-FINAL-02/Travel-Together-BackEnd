package com.traveltogether.place.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.place.dto.response.GetReviewChipsResponseDto;
import com.traveltogether.place.service.ReviewChipService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/categories")
public class CategoryController {
    private final ReviewChipService reviewChipService;

    /**
     * 카테고리 별 리뷰 칩 조회
     * @param categoryId
     * @return
     */
    @GetMapping("/{category_id}/review-chips")
    public ResponseEntity<BaseResponseDto<List<GetReviewChipsResponseDto>>> getReviewChips(@PathVariable("category_id") Long categoryId){

        return BaseResponseDto.ok(reviewChipService.getReviewChips(categoryId));
    }
}
