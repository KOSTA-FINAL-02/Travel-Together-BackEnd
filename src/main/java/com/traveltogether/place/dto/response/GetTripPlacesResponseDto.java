package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.PlaceSource;
import java.math.BigDecimal;

public record GetTripPlacesResponseDto(@JsonProperty("place_id") Long placeId,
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
                                       @JsonProperty("is_bookmarked") boolean isBookmarked) {

    public static GetTripPlacesResponseDto from(Place place, boolean isBookmarked) {
        return new GetTripPlacesResponseDto(place.getId(),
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
                                            place.getSourceId(), isBookmarked);
    }
}