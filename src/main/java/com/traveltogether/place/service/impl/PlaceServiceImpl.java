package com.traveltogether.place.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.dto.response.GetPlacesResponseDto;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.repository.BookmarkRepository;
import com.traveltogether.place.repository.PlaceRepository;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.service.TripService;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PlaceServiceImpl implements PlaceService {
    private final PlaceRepository placeRepository;
    private final BookmarkRepository bookmarkRepository;
    private final TripService tripService;

    /**
     * 장소 목록 조회 (홈)
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetPlacesResponseDto> getPlaces(Long regionId, Long categoryId, String keyword,
        Pageable pageable) {
        return findPlaces(regionId, categoryId, keyword, pageable).stream()
            .map(GetPlacesResponseDto::from)
            .toList();
    }

    /**
     * 여행 안에서 장소 목록 조회 (북마크 여부 포함)
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetTripPlacesResponseDto> getTripPlaces(Long memberId, Long tripId, Long regionId,
        Long categoryId, String keyword, Pageable pageable) {
        // 여행 멤버 확인
        tripService.validateTripMember(memberId, tripId);

        // 장소 조회
        List<Place> places = findPlaces(regionId, categoryId, keyword, pageable);
        if (places.isEmpty()) {
            return List.of();
        }

        // 이 여행에서 북마크한 장소를 한 번에 조회
        List<Long> placeIds = places.stream().map(Place::getId).toList();
        Set<Long> bookmarkedPlaceIds = bookmarkRepository.findBookmarkedPlaceIds(tripId, placeIds);

        return places.stream()
            .map(place -> GetTripPlacesResponseDto.from(place, bookmarkedPlaceIds.contains(place.getId())))
            .toList();
    }

    /**
     * 조건에 맞는 장소 조회 (공통)
     */
    private List<Place> findPlaces(Long regionId, Long categoryId, String keyword, Pageable pageable) {
        // 검색어가 비어 있으면 조건 제외, 있으면 부분 일치 패턴으로
        String pattern = (keyword == null || keyword.isBlank()) ? null : "%" + keyword.trim() + "%";

        Pageable stablePageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                                                 pageable.getSort().and(Sort.by("id"))); // 프론트가 보낸 정렬
        return placeRepository.findPlaces(regionId, categoryId, pattern, stablePageable).getContent();
    }

    /**
     * 장소 id로 단건 조회
     *
     * @param placeId
     */
    @Override
    @Transactional(readOnly = true)
    public Place getPlace(Long placeId) {
        return placeRepository.findById(placeId).orElseThrow(() -> new CustomException(ErrorCode.PLACE_NOT_FOUND));
    }
}

