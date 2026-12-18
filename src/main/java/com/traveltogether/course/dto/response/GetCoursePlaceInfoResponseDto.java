package com.traveltogether.course.dto.response;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Category;
import com.traveltogether.place.entity.Place;

/**
 * 코스 장소 줄에 보여 줄 장소 정보
 */
public record GetCoursePlaceInfoResponseDto(
	@JsonProperty("place_id") Long placeId,
	@JsonProperty("place_name") String placeName,
	@JsonProperty("category_name") String categoryName,
	String detail,
	BigDecimal x,
	BigDecimal y,
	@JsonProperty("thumbnail_url") String thumbnailUrl
) {

	/**
	 * category_name에는 대분류 코드(TOUR 등)를 넣는다.
	 */
	public static GetCoursePlaceInfoResponseDto from(Place place) {
		Category category = place.getCategory();
		return new GetCoursePlaceInfoResponseDto(
			place.getId(),
			place.getPlaceName(),
			category != null ? category.getCode().name() : null,
			place.getDetail(),
			place.getX(),
			place.getY(),
			place.getThumbnailUrl());
	}
}
