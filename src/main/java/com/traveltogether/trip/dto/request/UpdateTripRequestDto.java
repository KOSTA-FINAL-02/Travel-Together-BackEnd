package com.traveltogether.trip.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.global.validation.NoProfanity;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateTripRequestDto(@Size(max = 20)
                                   @JsonProperty("trip_name") @NoProfanity String tripName,
                                   @JsonProperty("start_date")
                                   LocalDate startDate,
                                   @JsonProperty("end_date") LocalDate endDate,
                                   @JsonProperty("region_id") Long regionId) {


}
