package com.traveltogether.place.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.place.dto.response.GetPlaceResponseDto;
import com.traveltogether.place.dto.response.GetPlacesResponseDto;
import com.traveltogether.place.dto.response.GetTripPlacesResponseDto;
import com.traveltogether.place.service.PlaceService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/places")
public class PlaceController {

	private final PlaceService placeService;

	/**
	 * 장소 목록 조회 (홈)
	 */
	@GetMapping
	public ResponseEntity<BaseResponseDto<List<GetPlacesResponseDto>>> getPlaces(
		@RequestParam(value = "region_id", required = false) Long regionId,
		@RequestParam(value = "category_id", required = false) Long categoryId,
		@RequestParam(value = "keyword", required = false) String keyword,
		@PageableDefault(size = 1, sort = "id") Pageable pageable) {

		return BaseResponseDto.ok(placeService.getPlaces(regionId, categoryId, keyword, pageable));
	}

	/**
	 * 여행 안에서 장소 목록 조회 (북마크 여부 포함)
	 */
	@GetMapping("/trips/{trip_id}")
	public ResponseEntity<BaseResponseDto<List<GetTripPlacesResponseDto>>> getTripPlaces(
		@PathVariable("trip_id") Long tripId,
		@RequestParam(value = "region_id", required = false) Long regionId,
		@RequestParam(value = "category_id", required = false) Long categoryId,
		@RequestParam(value = "keyword", required = false) String keyword,
		@PageableDefault(size = 20, sort = "id") Pageable pageable,
		@AuthenticationPrincipal CustomMemberDetails member) {

		return BaseResponseDto.ok(
			placeService.getTripPlaces(member.memberId(), tripId, regionId, categoryId, keyword, pageable));
	}

	/**
	 * 장소 상세 조회 (TOUR 장소는 실시간 정보 포함)
	 */
	@GetMapping("/{place_id}")
	public ResponseEntity<BaseResponseDto<GetPlaceResponseDto>> getPlaceDetail(
		@PathVariable("place_id") Long placeId) {

		return BaseResponseDto.ok(placeService.getPlaceDetail(placeId));
	}
}
