package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.JoinTripRequestDto;

public interface TripMemberService {

    /**
     * 여행 참여
     */
    Long createTripMember(Long memberId, JoinTripRequestDto requestDto);

}
