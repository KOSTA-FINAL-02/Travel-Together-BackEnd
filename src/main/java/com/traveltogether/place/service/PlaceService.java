package com.traveltogether.place.service;

import com.traveltogether.place.dto.response.GetPlacesResponseDto;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.entity.Place;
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
     * 장소 id로 단건 조회
     */
    Place getPlace(Long placeId);
}

