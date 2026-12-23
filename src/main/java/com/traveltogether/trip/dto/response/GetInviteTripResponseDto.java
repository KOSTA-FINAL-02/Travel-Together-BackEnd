package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.trip.entity.Trip;
import java.time.LocalDate;

/** 초대받은 여행 미리보기. 참여 전이라 카드에 보여 줄 값만 담는다 */
public record GetInviteTripResponseDto(
    @JsonProperty("trip_name") String tripName,
    @JsonProperty("start_date") LocalDate startDate,
    @JsonProperty("end_date") LocalDate endDate
) {
    // Entity -> DTO
    public static GetInviteTripResponseDto from(Trip trip){
        return new GetInviteTripResponseDto(trip.getTripName(), trip.getStartDate(), trip.getEndDate());
    }
}
