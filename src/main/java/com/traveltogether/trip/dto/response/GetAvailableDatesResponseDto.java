package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;

public record GetAvailableDatesResponseDto(@JsonProperty("available_date_id") Long availableDateId,
                                           @JsonProperty("trip_member_id") Long tripMemberId,
                                           LocalDate date) {
}
