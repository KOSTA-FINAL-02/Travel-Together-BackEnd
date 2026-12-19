package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateTripRequestDto;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.dto.response.GetTripResponseDto;
import com.traveltogether.trip.dto.response.GetTripsDetailResponseDto;
import com.traveltogether.trip.entity.Trip;
import java.util.List;

public interface TripService {
    /**
     * 여행 생성
     */
    Long createTrip(CreateTripRequestDto request, Long memberId);

    /**
     * 내 여행 목록 조회
     */
    List<GetTripsDetailResponseDto> getMyTrips(Long memberId);

    /**
     * 여행 단건 조회
     */
    GetTripDetailResponseDto getTripDetail(Long memberId, Long tripId);

    /**
     * 여행 정보 수정 - (방장만)
     *
     * 여행명, 여행날짜
     */
    GetTripResponseDto updateTrip(Long memberId, Long tripId, UpdateTripRequestDto requestDto);


    /**
     * 여행 유효성 검사
     * @param tripId
     * @return
     */
    Trip findTrip(Long tripId);

    /**
     * 여행 멤버 확인 (현재 참여 중이 아니면 FORBIDDEN)
     */
    void validateTripMember(Long memberId, Long tripId);
}
