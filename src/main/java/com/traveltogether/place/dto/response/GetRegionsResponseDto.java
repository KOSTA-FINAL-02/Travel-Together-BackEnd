package com.traveltogether.place.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.RegionGroup;
import java.util.List;

public record GetRegionsResponseDto(@JsonProperty("region_group_id") Long regionGroupId,
                                    @JsonProperty("region_group_name") String regionGroupName,
                                    List<RegionSummary> regions) {
    public record RegionSummary(@JsonProperty("region_id") Long regionId,
                                @JsonProperty("region_name") String regionName){
    }
    // Entity -> DTO
    public static GetRegionsResponseDto from(RegionGroup regionGroup){
        return new GetRegionsResponseDto(
            regionGroup.getId(),
            regionGroup.getRegionGroupName(),
            regionGroup.getRegions().stream().map(region -> new RegionSummary(region.getId(), region.getRegionName())).toList());

    }

}
