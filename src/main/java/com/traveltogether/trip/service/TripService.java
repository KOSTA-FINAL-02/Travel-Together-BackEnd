package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.CreateTripRequest;
import com.traveltogether.trip.dto.response.CreateTripResponse;

public interface TripService {

    /**
     * 여행 생성
     */
    CreateTripResponse createTrip(CreateTripRequest request/*, Long memberId*/);

}
