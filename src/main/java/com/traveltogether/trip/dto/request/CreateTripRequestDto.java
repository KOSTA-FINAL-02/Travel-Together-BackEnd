package com.traveltogether.trip.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.place.entity.Region;
import com.traveltogether.trip.entity.Trip;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTripRequestDto(
    @NotBlank @JsonProperty("trip_name") @Size(max = 20) String tripName,
    @Min(1) int duration,
    @NotNull @JsonProperty("region_id") Long regionId
) {

    // Dto -> Entity
    public Trip toEntity(Region region, String invitationCode) {
        return Trip.builder()
            .tripName(tripName)
            .duration(duration)
            .region(region)
            .invitationCode(invitationCode)
            .build();
    }
}
