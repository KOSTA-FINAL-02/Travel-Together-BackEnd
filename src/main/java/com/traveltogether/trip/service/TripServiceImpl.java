package com.traveltogether.trip.service;

import com.traveltogether.place.entity.Region;
import com.traveltogether.place.service.RegionService;
import com.traveltogether.trip.dto.request.TripCreateRequest;
import com.traveltogether.trip.dto.response.TripCreateResponse;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.repository.TripRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TripServiceImpl implements TripService {
    private final TripRepository tripRepository;
    private final RegionService regionService;



    /**
     * 여행 생성
     *
     * @param request
     */
    @Override
    @Transactional
    public TripCreateResponse createTrip(TripCreateRequest request) {
        // TODO 회원 유효성 확인

        // 지역 유효성 확인
        Region region = regionService.findRegion(request.getRegionId());

        // TODO 초대 코드 생성
        String invitationCode = UUID.randomUUID().toString().substring(0, 8);

        // 여행 저장
        Trip trip = tripRepository.save(request.toEntity(region, invitationCode));

        // TODO 생성한 회원을 여행 방장으로 저장


        return TripCreateResponse.from(trip);
    }
}
