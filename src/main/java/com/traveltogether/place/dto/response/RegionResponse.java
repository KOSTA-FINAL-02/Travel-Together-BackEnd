package com.traveltogether.place.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
//@Builder
@NoArgsConstructor
public class RegionResponse {
    private Long regionId;
    private String regionName;
    private String regionGroupName;



}
