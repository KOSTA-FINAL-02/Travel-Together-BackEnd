package com.traveltogether.trip.repository;

import com.traveltogether.trip.entity.Trip;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TripRepository extends JpaRepository<Trip, Long> {
    // 초대코드 중복 확인
    boolean existsByInvitationCode(String invitationCode);

    /** 여행 지역 id. 트랜잭션이 끝날 때까지 여행 행의 수정을 막는다. 잠근 값을 바로 읽도록 SQL로 조회한다 */
    @Query(value = "select region_id from trip where trip_id = :tripId for share", nativeQuery = true)
    Long findRegionIdForShare(@Param("tripId") Long tripId);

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
