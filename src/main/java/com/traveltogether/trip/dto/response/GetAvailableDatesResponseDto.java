package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.trip.entity.TripMember;
import java.time.LocalDate;
import java.util.List;

public record GetAvailableDatesResponseDto(@JsonProperty("trip_member_id") Long tripMemberId,
                                           @JsonProperty("member_id") Long memberId,
                                           String nickname,
                                           List<LocalDate> dates) {

    public static GetAvailableDatesResponseDto of(TripMember tripMember, List<LocalDate> dates) {
        return new GetAvailableDatesResponseDto(tripMember.getId(), tripMember.getMember().getId(),
                                                tripMember.getMember().getNickname(), dates);
    }
}