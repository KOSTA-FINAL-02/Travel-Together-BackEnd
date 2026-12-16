package com.traveltogether.place.service;

import com.traveltogether.place.entity.Region;

public interface RegionService {
    /**
     * 지역 유효성 검사
     */
    Region getRegion(Long id);

}
