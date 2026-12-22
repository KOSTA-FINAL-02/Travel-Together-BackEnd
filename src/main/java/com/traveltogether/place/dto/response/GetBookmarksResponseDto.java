package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Bookmark;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.enums.PlaceSource;
import java.math.BigDecimal;

public record GetBookmarksResponseDto(@JsonProperty("bookmark_id") Long bookmarkId,
                                      @JsonProperty("place_id")Long placeId,
                                      @JsonProperty("category_id") Long categoryId,
                                      @JsonProperty("region_id") Long regionId,
                                      @JsonProperty("region_name") String regionName,
                                      @JsonProperty("place_name") String placeName,
                                      BigDecimal x,
                                      BigDecimal y,
                                      String address,
                                      String detail,
                                      @JsonProperty("image_url") String imageUrl,
                                      @JsonProperty("thumbnail_url")String thumbnailUrl,
                                      PlaceSource source,
                                      @JsonProperty("source_id") String sourceId) {
    // Entity -> Dto
    public static GetBookmarksResponseDto from(Bookmark bookmark, Place place){
        return new GetBookmarksResponseDto(bookmark.getId(),
                                           place.getId(),
                                           place.getCategory().getId(),
                                           place.getRegion() != null ? place.getRegion().getId() : null,
                                           place.getRegion() != null ? place.getRegion().getRegionName() : null,
                                           place.getPlaceName(),
                                           place.getX(),
                                           place.getY(),
                                           place.getAddress(),
                                           place.getDetail(),
                                           place.getImageUrl(),
                                           place.getThumbnailUrl(),
                                           place.getSource(),
                                           place.getSourceId());
    }

}
