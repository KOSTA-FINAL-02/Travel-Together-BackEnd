package com.traveltogether.trip.event;

/** 멤버가 여행에서 나가거나 강퇴됨. 여행에 딸린 그 멤버의 데이터를 가진 도메인이 받아 정리한다 */
public record TripMemberLeftEvent(Long tripId, Long memberId) {
}
