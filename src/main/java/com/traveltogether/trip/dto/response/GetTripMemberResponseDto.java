package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.enums.TripRole;
import java.time.LocalDateTime;

public record GetTripMemberResponseDto(@JsonProperty("trip_member_id") Long tripMemberId,
                                       @JsonProperty("member_id") Long memberId,
                                       TripRole role,
                                       String nickname
                                       ) {
    public static GetTripMemberResponseDto from(TripMember tripMember){
        return new GetTripMemberResponseDto(tripMember.getId(),
                                            tripMember.getMember().getId(),
                                            tripMember.getRole(),
                                            tripMember.getMember().getNickname());
    }
}
