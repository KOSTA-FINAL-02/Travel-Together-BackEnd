package com.traveltogether.trip.repository;

import com.traveltogether.trip.dto.response.GetTripsResponseDto;
import com.traveltogether.trip.entity.Trip;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TripRepository extends JpaRepository<Trip, Long> {
    // 초대코드 중복 확인
    boolean existsByInvitationCode(String invitationCode);

    // 내가 속한 여행 조회
    @EntityGraph(attributePaths = "region")
    @Query("""
    select t from TripMember tm join tm.trip t
    where tm.member.id = :memberId and tm.leftAt is null
    order by t.startDate desc nulls first, t.id desc
    """)
    List<Trip> findMyTrips(Long memberId);

    Optional<Trip> findTripByInvitationCode(String invitationCode);

}
