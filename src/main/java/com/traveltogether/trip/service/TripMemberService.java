package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateChatNotificationRequestDto;
import com.traveltogether.trip.dto.response.GetTripMemberResponseDto;
import com.traveltogether.trip.entity.TripMember;
import java.util.List;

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
    void deleteTripMemberByHost(Long memberId, Long tripMemberId, Long tripId);

    /**
     * 여행 멤버 목록 조회
     */
    List<GetTripMemberResponseDto> getTripMembers(Long memberId, Long tripId);

    /**
     * 여행의 현재 멤버 여부 조회 (멤버가 아니거나 나갔으면 FORBIDDEN)
     */
    TripMember getActiveTripMember(Long tripId, Long memberId);

    /**
     * 여행의 현재 멤버 목록조회
     */
    List<TripMember> getActiveTripMembers(Long tripId);

    /**
     * 이 여행방의 내 채팅 알림 켜기·끄기
     */
    void updateChatNotification(Long memberId, Long tripId, UpdateChatNotificationRequestDto requestDto);

}
