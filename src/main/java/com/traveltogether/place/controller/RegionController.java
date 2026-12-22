package com.traveltogether.place.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.place.dto.response.GetRegionsResponseDto;
import com.traveltogether.place.service.RegionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/regions")
public class RegionController {
    private final RegionService regionService;

    /**
     * 도 - 지역 조회
     * @return
     */
    @GetMapping
    public ResponseEntity<BaseResponseDto<List<GetRegionsResponseDto>>> getRegions(){
        return BaseResponseDto.ok(regionService.getRegions());
    }

}
