package com.traveltogether.trip.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.global.validation.NoProfanity;
import com.traveltogether.place.entity.Region;
import com.traveltogether.trip.entity.Trip;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTripRequestDto(
    @NotBlank @JsonProperty("trip_name") @Size(max = 20) @NoProfanity String tripName,
    @Min(1) @Max(14) int duration
) {

    // Dto -> Entity
    public Trip toEntity(String invitationCode) {
        return Trip.builder()
            .tripName(tripName)
            .duration(duration)
            .invitationCode(invitationCode)
            .build();
    }
}
