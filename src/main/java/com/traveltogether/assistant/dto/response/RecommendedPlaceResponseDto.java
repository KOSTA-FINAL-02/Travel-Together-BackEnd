package com.traveltogether.assistant.dto.response;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.assistant.tool.PlaceTools;

/** AI 비서가 동선 근처에서 추천한 장소 카드 하나. reviewChips는 많이 선택된 순서다 */
public record RecommendedPlaceResponseDto(
	@JsonProperty("place_id") Long placeId,
	@JsonProperty("place_name") String placeName,
	String address,
	@JsonProperty("thumbnail_url") String thumbnailUrl,
	int day,
	@JsonProperty("near_place_name") String nearPlaceName,
	@JsonProperty("distance_meters") int distanceMeters,
	@JsonProperty("is_bookmarked") boolean isBookmarked,
	@JsonProperty("review_count") int reviewCount,
	@JsonProperty("review_chips") List<String> reviewChips
) {

	private static final int CHIP_SIZE = 2;

	/** 추천이 없으면 null */
	public static List<RecommendedPlaceResponseDto> listOf(List<PlaceTools.Recommendation> places) {
		if (places == null || places.isEmpty()) {
			return null;
		}
		return places.stream().map(RecommendedPlaceResponseDto::from).toList();
	}

	private static RecommendedPlaceResponseDto from(PlaceTools.Recommendation place) {
		return new RecommendedPlaceResponseDto(place.placeId(), place.placeName(), place.address(),
			place.thumbnailUrl(), place.day(), place.nearPlaceName(), place.distanceMeters(), place.bookmarked(),
			place.reviewCount(), place.reviewChips().keySet().stream().limit(CHIP_SIZE).toList());
	}
}
