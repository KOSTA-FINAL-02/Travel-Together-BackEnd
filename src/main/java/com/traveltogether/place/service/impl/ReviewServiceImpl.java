package com.traveltogether.place.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.place.dto.request.CreateReviewRequestDto;
import com.traveltogether.place.dto.request.UpdateReviewRequestDto;
import com.traveltogether.place.dto.response.GetMyReviewResponseDto;
import com.traveltogether.place.dto.response.GetReviewResponseDto;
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

        // 칩 유효성 검증
        List<ReviewChip> chips = getValidReviewChips(requestDto.reviewChipIds(), place);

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
    public List<GetReviewResponseDto> getReviews(Long placeId) {
        // 장소 유효성
        placeService.getPlace(placeId);

        // 리뷰 조회
        List<Review> reviews= reviewRepository.findByPlaceIdOrderByIdDesc(placeId);

        return reviews.stream().map(GetReviewResponseDto::from).toList();
    }


    /**
     * id로 리뷰 조회
     *
     * @param reviewId
     */
    @Override
    @Transactional(readOnly = true)
    public Review getReview(Long reviewId) {
        return reviewRepository.findById(reviewId)
            .orElseThrow(() -> new CustomException(ErrorCode.REVIEW_NOT_FOUND));
    }

    /**
     * 마이페이지 리뷰 조회
     *
     * @param memberId
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetMyReviewResponseDto> getMyReviews(Long memberId) {
        List<Review> reviews = reviewRepository.findByMemberIdOrderByIdDesc(memberId);

        return reviews.stream().map(GetMyReviewResponseDto::from).toList();
    }

    /**
     * 후기 수정 - 상세 페이지
     *
     * @param memberId
     * @param placeId
     * @param reviewId
     * @param requestDto
     */
    @Override
    @Transactional
    public GetReviewResponseDto updateReview(Long memberId, Long placeId, Long reviewId,
        UpdateReviewRequestDto requestDto) {

        // 리뷰 유효성 체크
        Review review = getOwnedReview(memberId, reviewId);

        // 장소 유효성
        if(!review.getPlace().getId().equals(placeId)){
            throw new CustomException(ErrorCode.REVIEW_NOT_FOUND);
        }

        // 칩 유효성 체크
        List<ReviewChip> chips = getValidReviewChips(requestDto.reviewChipIds(), review.getPlace());

        review.update(requestDto.content(), chips);
        reviewRepository.flush(); // update 바로 보내기(updatedAt 시간 적용 위함)

        return GetReviewResponseDto.from(review);
    }

    /**
     * 리뷰 수정 - 마이페이지
     *
     * @param memberId
     * @param reviewId
     * @param requestDto
     */
    @Override
    @Transactional
    public GetMyReviewResponseDto updateMyReview(Long memberId, Long reviewId,
        UpdateReviewRequestDto requestDto) {
        // 리뷰 유효성 체크
        Review review = getOwnedReview(memberId, reviewId);

        // 칩 유효성 체크
        List<ReviewChip> chips = getValidReviewChips(requestDto.reviewChipIds(), review.getPlace());

        // 수정
        review.update(requestDto.content(), chips);
        reviewRepository.flush(); // update 바로 보내기(updatedAt 시간 적용 위함)

        return GetMyReviewResponseDto.from(review);
    }

    /**
     * 리뷰 조회와 작성자 확인 (리뷰가 없으면 404, 작성자가 아니면 403)
     */
    private Review getOwnedReview(Long memberId, Long reviewId) {
        Review review = getReview(reviewId);

        if (!review.getMember().getId().equals(memberId)) {
            throw new CustomException(ErrorCode.FORBIDDEN);
        }
        return review;
    }

    /**
     * 요청한 칩 id를 검증해서 칩 목록으로 변환 (중복 제거, 장소 카테고리의 칩인지 확인)
     */
    private List<ReviewChip> getValidReviewChips(List<Long> reviewChipIds, Place place) {
        // 칩 id 중복 제거
        List<Long> chipIds = reviewChipIds == null
            ? List.of()
            : reviewChipIds.stream().distinct().toList();

        // 칩이 목록이면 칩 확인 DB 조회 건너뛰고 빈 배열 리턴
        if (chipIds.isEmpty()) {
            return List.of();
        }

        // 이 장소의 카테고리에 속한 칩인지 확인 (없는 id나 다른 카테고리 칩이 섞이면 개수가 달라져요)
        List<ReviewChip> chips = reviewChipRepository.findByIdInAndCategoryId(chipIds, place.getCategory().getId());
        if (chips.size() != chipIds.size()) {
            throw new CustomException(ErrorCode.INVALID_REVIEW_CHIP);
        }
        return chips;
    }

    /**
     * 리뷰 삭제
     *
     * @param memberId
     * @param reviewId
     */
    @Override
    @Transactional
    public void deleteReview(Long memberId, Long reviewId) {
        Review review = getOwnedReview(memberId, reviewId);
        reviewRepository.delete(review);
    }
}
