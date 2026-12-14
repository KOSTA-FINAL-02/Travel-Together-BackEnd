package com.traveltogether.trip.dto.response;

import com.traveltogether.trip.entity.Trip;
import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class TripCreateResponse {
    private Long tripId;
    private String tripName;
    private int duration;
    private LocalDate startDate;
    private LocalDate endDate;
    private Long regionId;
    private String regionName;
    private String invitationCode;

    public static TripCreateResponse from(Trip trip) {
        return TripCreateResponse.builder()
            .tripId(trip.getId())
            .tripName(trip.getTripName())
            .duration(trip.getDuration())
            .startDate(trip.getStartDate())
            .endDate(trip.getEndDate())
            .regionId(trip.getRegion().getId())
            .regionName(trip.getRegion().getRegionName())
            .invitationCode(trip.getInvitationCode())
            .build();
    }

}
