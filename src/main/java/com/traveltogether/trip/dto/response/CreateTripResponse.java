package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.trip.entity.Trip;
import java.time.LocalDate;

public record CreateTripResponse(
    @JsonProperty("trip_id") Long tripId,
    @JsonProperty("trip_name") String tripName,
    int duration,
    @JsonProperty("start_date") LocalDate startDate,
    @JsonProperty("end_date") LocalDate endDate,
    @JsonProperty("region_id") Long regionId,
    @JsonProperty("region_name") String regionName,
    @JsonProperty("invitation_code") String invitationCode
) {

    public static CreateTripResponse from(Trip trip) {
        return new CreateTripResponse(
            trip.getId(),
            trip.getTripName(),
            trip.getDuration(),
            trip.getStartDate(),
            trip.getEndDate(),
            trip.getRegion().getId(),
            trip.getRegion().getRegionName(),
            trip.getInvitationCode()
        );
    }
}
