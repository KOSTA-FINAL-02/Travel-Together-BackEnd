package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.trip.entity.Trip;
import java.time.LocalDate;

public record UpdateTripResponse(@JsonProperty("trip_id") Long tripId, @JsonProperty("trip_name") String tripName ,@JsonProperty("start_date")
                                 LocalDate startDate, @JsonProperty("end_date") LocalDate endDate) {
    public static UpdateTripResponse from(Trip trip) {
        return new UpdateTripResponse(
            trip.getId(),
            trip.getTripName(),
            trip.getStartDate(),
            trip.getEndDate()
        );
    }
}
