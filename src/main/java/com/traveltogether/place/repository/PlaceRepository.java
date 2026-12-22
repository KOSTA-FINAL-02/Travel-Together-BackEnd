package com.traveltogether.place.repository;

import java.util.Collection;
import java.util.List;
import java.math.BigDecimal;
import com.traveltogether.place.enums.CategoryCode;
import com.traveltogether.place.entity.Place;
import java.util.Optional;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;

public interface PlaceRepository extends JpaRepository<Place, Long> {

    /**
     * 좌표에서 가까운 순. 조건은 findPlaces와 같다. 좌표 차이의 제곱으로 비교해 거리는 근사값이다
     */
    @Query("""
        select p from Place p
        where p.region.id = :regionId
          and (:categoryId is null or p.category.id = :categoryId)
          and (:keyword is null or p.placeName like :keyword)
          and p.id <> :excludeId
        order by (p.x - :x) * (p.x - :x) + (p.y - :y) * (p.y - :y), p.id
        """)
    List<Place> findNearbyPlaces(@Param("regionId") Long regionId, @Param("categoryId") Long categoryId,
        @Param("keyword") String keyword, @Param("excludeId") Long excludeId, @Param("x") BigDecimal x,
        @Param("y") BigDecimal y, Pageable pageable);

    /**
     * 여러 좌표 중 가장 가까운 것까지의 거리가 짧은 순. xs와 ys는 쉼표로 이은 좌표이고 순서가 짝이다.
     * pattern은 띄어쓰기를 뺀 이름에 맞춰 보는 정규식이다. 경도 차이에는 우리나라 위도의 cos(36도)를 곱한 근사값이다
     */
    @Query(value = """
        select p.* from place p
        where p.region_id = :regionId
          and (cast(:categoryId as bigint) is null or p.category_id = :categoryId)
          and (cast(:pattern as text) is null or replace(p.place_name, ' ', '') ~ :pattern)
          and p.place_id not in (:excludedIds)
        order by (
            select min(power((p.x - a.x) * 0.81, 2) + power(p.y - a.y, 2))
            from unnest(cast(string_to_array(:xs, ',') as float8[]),
                        cast(string_to_array(:ys, ',') as float8[])) as a(x, y)
        ), p.place_id
        limit :size
        """, nativeQuery = true)
    List<Place> findPlacesNearPoints(@Param("regionId") Long regionId, @Param("categoryId") Long categoryId,
        @Param("pattern") String pattern, @Param("excludedIds") Collection<Long> excludedIds,
        @Param("xs") String xs, @Param("ys") String ys, @Param("size") int size);

    /**
     * 이름으로 찾기. 띄어쓰기를 무시한 부분 일치이고, 관광공사 사진이 있는 곳, 관광공사 장소, 나머지 순이다.
     * 같은 순위에서는 이름이 짧은(검색어에 가까운) 곳이 먼저다
     */
    @Query("""
        select p from Place p
        where p.region.id = :regionId
          and (:categoryId is null or p.category.id = :categoryId)
          and replace(p.placeName, ' ', '') like :pattern
        order by case
            when p.source = com.traveltogether.place.enums.PlaceSource.TOUR and p.imageUrl <> '' then 0
            when p.source = com.traveltogether.place.enums.PlaceSource.TOUR then 1
            else 2 end,
          length(p.placeName), p.id
        """)
    List<Place> findPlacesByName(@Param("regionId") Long regionId, @Param("categoryId") Long categoryId,
        @Param("pattern") String pattern, Pageable pageable);

    /** 카테고리 코드의 category_id */
    @Query("select c.id from Category c where c.code = :code")
    Optional<Long> findCategoryId(@Param("code") CategoryCode code);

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
