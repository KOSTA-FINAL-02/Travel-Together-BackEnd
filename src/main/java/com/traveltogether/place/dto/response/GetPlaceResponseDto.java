package com.traveltogether.place.dto.response;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.PlaceSource;

/**
 * 장소 상세 조회 응답. DB에 있는 기본 정보는 항상 내려주고, 실시간 정보(placeDetail)는
 * VWORLD 장소이거나 TourAPI를 부르지 못하면 null이다.
 */
public record GetPlaceResponseDto(@JsonProperty("place_id") Long placeId,
								  @JsonProperty("category_id") Long categoryId,
								  @JsonProperty("region_id") Long regionId,
								  @JsonProperty("place_name") String placeName,
								  @JsonProperty("region_name") String regionName,
								  BigDecimal x,
								  BigDecimal y,
								  String address,
								  String detail,
								  @JsonProperty("image_url") String imageUrl,
								  @JsonProperty("thumbnail_url") String thumbnailUrl,
								  PlaceSource source,
								  @JsonProperty("source_id") String sourceId,
								  @JsonProperty("place_detail") GetPlaceDetailResponseDto placeDetail) {

	public static GetPlaceResponseDto of(Place place, GetPlaceDetailResponseDto placeDetail) {
		return new GetPlaceResponseDto(
			place.getId(),
			place.getCategory().getId(),
			place.getRegion() != null ? place.getRegion().getId() : null,
			place.getPlaceName(),
			place.getRegion() != null ? place.getRegion().getRegionName() : null,
			place.getX(),
			place.getY(),
			place.getAddress(),
			place.getDetail(),
			place.getImageUrl(),
			place.getThumbnailUrl(),
			place.getSource(),
			place.getSourceId(),
			placeDetail);
	}
}
