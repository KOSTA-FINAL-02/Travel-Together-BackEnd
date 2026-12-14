package com.traveltogether.place.service;

import com.traveltogether.place.dto.response.RegionResponse;
import com.traveltogether.place.entity.Region;
import java.util.List;

public interface RegionService {
    /**
     * 지역 조회
     */
    List<RegionResponse> getRegions();

    /**
     * 지역id로 지역 찾기(지역 유효성 검사)
     */
    // TODO 에러처리
    Region findRegion(Long id);
}
