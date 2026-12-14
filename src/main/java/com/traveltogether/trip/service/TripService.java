package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.TripCreateRequest;
import com.traveltogether.trip.dto.response.TripCreateResponse;

public interface TripService {

    /**
     * 여행 생성
     */
    TripCreateResponse createTrip(TripCreateRequest request/*, Long memberId*/);

}
