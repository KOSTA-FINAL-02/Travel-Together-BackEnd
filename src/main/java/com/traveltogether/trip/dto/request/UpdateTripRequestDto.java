package com.traveltogether.trip.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateTripRequestDto(@Size(max = 20)
                                   @JsonProperty("trip_name") String tripName,
                                   @JsonProperty("start_date")
                                   LocalDate startDate,
                                   @JsonProperty("end_date") LocalDate endDate,
                                   @JsonProperty("region_id") Long regionId) {


}
