package com.traveltogether.place.service;

import com.traveltogether.place.entity.Region;
import com.traveltogether.place.repository.RegionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class RegionServiceImpl implements RegionService{
    private final RegionRepository regionRepository;

    /**
     * 지역id로 지역 찾기(지역 유효성 검사)
     *
     * @param id
     */
    @Override
    public Region findRegion(Long id) {
        return regionRepository.findById(id).orElseThrow(() -> new ResponseStatusException(
            HttpStatus.NOT_FOUND, "존재하지 않는 지역입니다."));
    }
}
