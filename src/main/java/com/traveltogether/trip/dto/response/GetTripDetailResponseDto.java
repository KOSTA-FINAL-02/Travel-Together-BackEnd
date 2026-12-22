package com.traveltogether.trip.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.enums.TripRole;
import com.traveltogether.trip.enums.TripStatus;
import java.time.LocalDate;
import java.util.List;

public record GetTripDetailResponseDto(@JsonProperty("trip_id") Long tripId,
                                       @JsonProperty("trip_name") String tripName,
                                       int duration,
                                       @JsonProperty("start_date") LocalDate startDate,
                                       @JsonProperty("end_date") LocalDate endDate,
                                       @JsonProperty("region_id") Long regionId,
                                       @JsonProperty("region_name") String regionName,
                                       TripStatus status,
                                       @JsonProperty("invitation_code") String invitationCode,
                                       @JsonProperty("trip_members") List<TripMemberSummary> tripMembers) {
    public record TripMemberSummary(@JsonProperty("member_id") Long memberId ,String nickname, TripRole role/*, @JsonProperty("profile_img") String profileImg*/){
    }
    // Entity -> DTO
    public static GetTripDetailResponseDto from(Trip trip, List<TripMember> members, boolean isHost) {
        TripStatus status = trip.getEndDate() != null && trip.getEndDate().isBefore(LocalDate.now())
            ? TripStatus.COMPLETED : TripStatus.UPCOMING;

        return new GetTripDetailResponseDto(trip.getId(),
                                            trip.getTripName(),
                                            trip.getDuration(),
                                            trip.getStartDate(),
                                            trip.getEndDate(),
                                            trip.getRegion() != null ? trip.getRegion().getId() : null,
                                            trip.getRegion() != null ? trip.getRegion().getRegionName() : null,
                                            status,
                                            isHost ? trip.getInvitationCode() : null,
                                            members.stream().map(member -> new TripMemberSummary(member.getMember().getId(), member.getMember().getNickname(), member.getRole())).toList());
    }
}
