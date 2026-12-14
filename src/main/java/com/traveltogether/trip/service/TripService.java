package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.CreateTripRequest;
import com.traveltogether.trip.dto.request.SaveAvailableDateRequest;
import com.traveltogether.trip.dto.request.UpdateTripRequest;
import com.traveltogether.trip.dto.response.CreateTripResponse;
import com.traveltogether.trip.dto.response.GetTripResponse;
import com.traveltogether.trip.dto.response.SaveAvailableDateResponse;
import com.traveltogether.trip.dto.response.UpdateTripResponse;

public interface TripService {

    /**
     * 여행 생성
     */
    CreateTripResponse createTrip(CreateTripRequest request/*, Long memberId*/);

    /**
     * 여행 상세 조회
     */
    GetTripResponse getTrip(Long tripId/*, Long memberId*/);

    /**
     * 여행 정보 수정
     */
    UpdateTripResponse updateTrip(Long tripId, UpdateTripRequest request);


    /**
     * 가능 날짜 등록 / 수정
     */
    SaveAvailableDateResponse SaveMyAvailableDates(SaveAvailableDateRequest request/*, Long memberId*/);
}
