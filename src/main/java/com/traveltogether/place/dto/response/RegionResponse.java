package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Region;

public record RegionResponse(
    @JsonProperty("region_id") Long regionId,
    @JsonProperty("region_name") String regionName,
    @JsonProperty("region_group_name") String regionGroupName
) {

    public static RegionResponse from(Region region) {
        return new RegionResponse(
            region.getId(),
            region.getRegionName(),
            region.getRegionGroup().getRegionGroupName()
        );
    }
}
