package com.traveltogether.place.repository;

import com.traveltogether.place.entity.ReviewChip;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewChipRepository extends JpaRepository<ReviewChip, Long> {

    /**
     * 칩 id 중 해당 카테고리에 속한 칩만 조회
     */
    List<ReviewChip> findByIdInAndCategoryId(List<Long> ids, Long categoryId);

    /**
     * 카테고리 id로 리뷰 칩 조회
     */
    List<ReviewChip> findByCategoryIdOrderByIdAsc(Long categoryId);
}
