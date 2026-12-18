package com.traveltogether.place.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.place.dto.request.CreateReviewRequestDto;
import com.traveltogether.place.dto.response.GetReviewsResponseDto;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.entity.Review;
import com.traveltogether.place.entity.ReviewChip;
import com.traveltogether.place.repository.ReviewChipRepository;
import com.traveltogether.place.repository.ReviewRepository;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.place.service.ReviewService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewServiceImpl implements ReviewService {
    private final ReviewRepository reviewRepository;
    private final PlaceService placeService;
    private final MemberService memberService;
    private final ReviewChipRepository reviewChipRepository;

    /**
     * 리뷰 작성
     *
     * @param memberId
     * @param placeId
     * @param requestDto
     */
    @Override
    @Transactional
    public Long createReview(Long memberId, Long placeId,
        CreateReviewRequestDto requestDto) {
        // 회원 유효성
        Member member = memberService.getMember(memberId);
        // 장소 유효성
        Place place = placeService.getPlace(placeId);

        // 칩 id 중복 제거
        List<Long> chipIds = requestDto.reviewChipIds() == null
            ? List.of()
            : requestDto.reviewChipIds().stream().distinct().toList();

        // 이 장소의 카테고리에 속한 칩인지 확인
        List<ReviewChip> chips = chipIds.isEmpty()
            ? List.of()
            : reviewChipRepository.findByIdInAndCategoryId(chipIds, place.getCategory().getId());
        if (chips.size() != chipIds.size()) {
            throw new CustomException(ErrorCode.INVALID_REVIEW_CHIP);
        }

        // 리뷰 생성
        Review review = Review.create(member, place, requestDto.content());
        // 리뷰 칩 저장
        chips.forEach(review :: addReviewChip);

        return reviewRepository.save(review).getId();
    }

    /**
     * 장소에 대한 리뷰 조회
     *
     * @param placeId
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetReviewsResponseDto> getReviews(Long placeId) {
        // 장소 유효성
        placeService.getPlace(placeId);

        // 리뷰 조회
        List<Review> reviews= reviewRepository.findByPlaceIdOrderByIdDesc(placeId);

        return reviews.stream().map(GetReviewsResponseDto::from).toList();
    }
}
