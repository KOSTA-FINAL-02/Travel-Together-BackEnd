package com.traveltogether.place.controller;

import com.traveltogether.global.dto.BaseResponseDto;
import com.traveltogether.place.dto.response.RegionResponse;
import com.traveltogether.place.service.RegionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/regions")
public class RegionController {
    private final RegionService regionService;

    /**
     * 지역 조회
     */
    @GetMapping
    public BaseResponseDto<List<RegionResponse>> getRegions() {
        return BaseResponseDto.ok(regionService.getRegions());
    }
}
