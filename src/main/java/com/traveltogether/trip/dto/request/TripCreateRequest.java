package com.traveltogether.trip.dto.request;

import com.traveltogether.place.entity.Region;
import com.traveltogether.trip.entity.Trip;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
//@Builder
@NoArgsConstructor
public class TripCreateRequest {
    @NotBlank
    private String tripName;

    @Min(1)
    private int duration;

    @NotNull
    private Long regionId;

    public Trip toEntity(Region region, String invitationCode) {
        return Trip.builder()
            .tripName(tripName)
            .duration(duration)
            .region(region)
            .invitationCode(invitationCode)
            .build();
    }


}
