package com.traveltogether.trip.event;

/** 멤버가 초대 코드로 여행에 참여함. 여행을 만든 방장은 해당하지 않는다 */
public record TripMemberJoinedEvent(Long tripId, Long memberId) {
}
