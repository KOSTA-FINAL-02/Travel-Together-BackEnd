package com.traveltogether.place.service;

import com.traveltogether.place.dto.response.GetPlaceResponseDto;
import com.traveltogether.place.dto.response.GetPlacesResponseDto;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.CategoryCode;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface PlaceService {

    /**
     * 장소 목록 조회 (홈)
     */
    List<GetPlacesResponseDto> getPlaces(Long regionId, Long categoryId, String keyword, Pageable pageable);

    /**
     * 여행 안에서 장소 목록 조회 (북마크 여부 포함)
     */
    List<GetTripPlacesResponseDto> getTripPlaces(Long memberId, Long tripId, Long regionId, Long categoryId,
        String keyword, Pageable pageable);

    /**
     * 여행 지역에서 기준 장소와 가까운 순으로 조회 (북마크 여부 포함)
     */
    List<GetTripPlacesResponseDto> getNearbyTripPlaces(Long memberId, Long tripId, Long regionId, Long categoryId,
        String keyword, Long nearPlaceId, int size);

    /**
     * 여행 지역에서 여러 지점 중 하나와 가까운 순으로 조회 (북마크 여부 포함).
     * keywords 중 하나라도 이름에 들어간 곳을 찾고, 비어 있으면 이름으로 거르지 않는다. excludedPlaceIds는 비울 수 없다
     */
    List<GetTripPlacesResponseDto> getTripPlacesNearPoints(Long memberId, Long tripId, Long regionId, Long categoryId,
        List<String> keywords, List<Point> points, Collection<Long> excludedPlaceIds, int size);

    /** x는 경도, y는 위도 */
    record Point(BigDecimal x, BigDecimal y) {
    }

    /**
     * 여행 지역에서 이름으로 조회. 잘 알려졌을 가능성이 높은 곳부터
     */
    List<GetTripPlacesResponseDto> getTripPlacesByName(Long memberId, Long tripId, Long regionId, Long categoryId,
        String name, int size);

    /**
     * 장소 id로 단건 조회
     */
    Place getPlace(Long placeId);

    /**
     * 카테고리 코드의 category_id. 기준 데이터에 없으면 null
     */
    Long getCategoryId(CategoryCode code);

    /**
     * 장소 상세 조회 - TOUR 장소는 TourAPI에서 실시간 정보를 함께 가져온다
     */
    GetPlaceResponseDto getPlaceDetail(Long placeId);
}
