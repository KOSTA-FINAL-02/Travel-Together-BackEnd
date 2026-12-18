package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.entity.TripMember;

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

    /**
     * 여행 멤버 유효성 검사 (나간 멤버 제외) - 다른 도메인에서 여행 멤버인지 확인할 때 호출
     */
    TripMember getTripMember(Long tripId, Long memberId);

}
