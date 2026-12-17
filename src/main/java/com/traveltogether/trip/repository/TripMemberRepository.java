package com.traveltogether.trip.repository;

import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripMemberRepository extends JpaRepository<TripMember, Long> {

    /**
     * 여러 여행의 현재 멤버를 회원정보까지 불러오기
     */
    @EntityGraph(attributePaths = "member")
    List<TripMember>findByTripInAndLeftAtIsNull(List<Trip> trips);

}
