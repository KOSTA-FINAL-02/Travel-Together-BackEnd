package com.traveltogether.place.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

public record CreateBookmarkRequestDto(@NotNull  @JsonProperty("place_id") Long placeId ) {

}
