package com.traveltogether.place.service.impl;

import com.traveltogether.place.dto.response.GetReviewChipsResponseDto;
import com.traveltogether.place.repository.ReviewChipRepository;
import com.traveltogether.place.service.ReviewChipService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewChipServiceImpl implements ReviewChipService {
    private final ReviewChipRepository reviewChipRepository;

    /**
     * 카테고리별 리뷰 칩 조회
     *
     * @param categoryId
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetReviewChipsResponseDto> getReviewChips(Long categoryId) {

        return reviewChipRepository.findByCategoryIdOrderByIdAsc(categoryId).stream().map(GetReviewChipsResponseDto::from).toList();
    }
}
