package com.traveltogether.trip.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record JoinTripRequestDto(@NotBlank @JsonProperty("invitation_code") String invitationCode) {

}
