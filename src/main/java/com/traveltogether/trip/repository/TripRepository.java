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

    /**
     * 참여용: 초대 코드의 여행을 찾고 트랜잭션이 끝날 때까지 잠근다.
     * 혼자 남은 방장의 탈퇴(여행 삭제)와 겹치면 기다렸다가, 삭제됐으면 빈 값을 돌려준다
     */
    @Query(value = "select * from trip where invitation_code = :invitationCode for no key update", nativeQuery = true)
    Optional<Trip> findByInvitationCodeForUpdate(@Param("invitationCode") String invitationCode);

    /** 탈퇴용: 남은 멤버를 조회하기 전에 여행 행을 잠가, 그 사이에 참여가 확정되지 않게 한다 */
    @Query(value = "select trip_id from trip where trip_id = :tripId for no key update", nativeQuery = true)
    Long lockById(@Param("tripId") Long tripId);

}
