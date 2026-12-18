package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.entity.TripMember;

public interface TripMemberService {

    /**
     * 여행 참여
     */
    Long createTripMember(Long memberId, JoinTripRequestDto requestDto);

    /**
     * 여행의 현재 멤버 조회 (멤버가 아니거나 나갔으면 FORBIDDEN)
     */
    TripMember getActiveTripMember(Long tripId, Long memberId);

}
