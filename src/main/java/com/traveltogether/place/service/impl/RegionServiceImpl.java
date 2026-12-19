package com.traveltogether.place.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.dto.response.GetRegionsResponseDto;
import com.traveltogether.place.entity.Region;
import com.traveltogether.place.entity.RegionGroup;
import com.traveltogether.place.repository.RegionGroupRepository;
import com.traveltogether.place.repository.RegionRepository;
import com.traveltogether.place.service.RegionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RegionServiceImpl implements RegionService {

    private final RegionRepository regionRepository;
    private final RegionGroupRepository regionGroupRepository;

    /**
     * 도-지역 조회
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetRegionsResponseDto> getRegions() {
        List<RegionGroup> regionGroups = regionGroupRepository.findAllByOrderByIdAsc();

        return regionGroups.stream().map(GetRegionsResponseDto::from).toList();
    }

    /**
     * 지역 유효성 검사
     *
     * @param id
     */
    @Override
    @Transactional(readOnly = true)
    public Region getRegion(Long id) {
        return regionRepository.findById(id).orElseThrow(() -> new CustomException(ErrorCode.REGION_NOT_FOUND));
    }
}
