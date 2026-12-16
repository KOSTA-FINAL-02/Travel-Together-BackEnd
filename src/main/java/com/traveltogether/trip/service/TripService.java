package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.CreateTripRequestDto;

public interface TripService {
    /**
     * 여행 생성
     */
    Long createTrip(CreateTripRequestDto request, Long memberId);

}
