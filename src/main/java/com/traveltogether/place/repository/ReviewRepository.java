package com.traveltogether.place.repository;

import com.traveltogether.place.entity.Review;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    /**
     * 장소의 리뷰 목록 조회
     * @param placeId
     * @return
     */
    @EntityGraph(attributePaths = {"member", "reviewChipSelections", "reviewChipSelections.reviewChip"})
    List<Review> findByPlaceIdOrderByIdDesc(Long placeId);

    /**
     * 내 리뷰 목록 조회
     */
    @EntityGraph(attributePaths = {"place", "place.category", "reviewChipSelections", "reviewChipSelections.reviewChip"})
    List<Review> findByMemberIdOrderByIdDesc(Long memberId);

}
