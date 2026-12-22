package com.traveltogether.place.service;

import com.traveltogether.place.dto.response.GetRegionsResponseDto;
import com.traveltogether.place.entity.Region;
import java.util.List;

public interface RegionService {
    /**
     * 도-지역 조회
     */
    List<GetRegionsResponseDto> getRegions();

    /**
     * 지역 유효성 검사
     */
    Region getRegion(Long id);

}
