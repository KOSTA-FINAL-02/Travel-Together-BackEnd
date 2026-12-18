package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.JoinTripRequestDto;

public interface TripMemberService {

    /**
     * 여행 참여
     */
    Long createTripMember(Long memberId, JoinTripRequestDto requestDto);

    /**
     * 여행 나가기
     */
    void deleteTripMember(Long memberId, Long tripId);

    /**
     * 여행 강퇴
     */
    void deleteTripMemberByHost (Long memberId, Long tripMemberId, Long tripId);

}
