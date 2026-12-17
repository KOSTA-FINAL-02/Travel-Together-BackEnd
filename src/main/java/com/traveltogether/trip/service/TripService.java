package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateTripRequestDto;
import com.traveltogether.trip.dto.response.GetTripResponseDto;
import com.traveltogether.trip.dto.response.GetTripsResponseDto;
import com.traveltogether.trip.enums.TripStatus;
import java.awt.print.Pageable;
import java.util.List;

public interface TripService {
    /**
     * 여행 생성
     */
    Long createTrip(CreateTripRequestDto request, Long memberId);

    /**
     * 내 여행 목록 조회
     */
    List<GetTripsResponseDto> getMyTrips(Long memberId);

    /**
     * 여행 정보 수정 - (방장만)
     *
     * 여행명, 여행날짜
     */
    GetTripResponseDto updateTrip(Long memberId, Long tripId, UpdateTripRequestDto requestDto);



}
