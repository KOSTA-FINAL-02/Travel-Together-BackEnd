package com.traveltogether.place.repository;

import com.traveltogether.place.entity.Place;
import java.util.Optional;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

public interface PlaceRepository extends JpaRepository<Place, Long> {

    /**
     * 장소 목록 조회 - 지역, 카테고리, 검색어(부분 일치 패턴)는 null이면 조건에서 제외
     */
    @Query("""
        select p from Place p
        where (:regionId is null or p.region.id = :regionId)
          and (:categoryId is null or p.category.id = :categoryId)
          and (:keyword is null or p.placeName like :keyword)
        """)
    Slice<Place> findPlaces(@Param("regionId") Long regionId, @Param("categoryId") Long categoryId,
        @Param("keyword") String keyword, Pageable pageable);

    /**
     * 장소 단건 조회 - 카테고리와 지역을 함께 가져온다
     */
    @Query("""
        select p from Place p
        join fetch p.category
        left join fetch p.region
        where p.id = :placeId
        """)
    Optional<Place> findWithCategoryAndRegionById(@Param("placeId") Long placeId);

}
