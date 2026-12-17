package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.trip.entity.Trip;
import java.time.LocalDate;

public record GetTripResponseDto(
    @JsonProperty("trip_id") Long tripId,
    @JsonProperty("trip_name") String tripName,
    int duration,
    @JsonProperty("start_date") LocalDate startDate,
    @JsonProperty("end_date") LocalDate endDate,
    @JsonProperty("region_id") Long regionId,
    @JsonProperty("region_name") String regionName,
    @JsonProperty("invitation_code") String invitationCode
) {
    // Entity -> DTO
    public static GetTripResponseDto from(Trip trip){
        return new GetTripResponseDto(trip.getId(), trip.getTripName(), trip.getDuration(),
                                      trip.getStartDate(), trip.getEndDate(),
                                      trip.getRegion() != null ? trip.getRegion().getId() : null, trip.getRegion() != null ? trip.getRegion().getRegionName() : null,
                                      trip.getInvitationCode());
    }
}
