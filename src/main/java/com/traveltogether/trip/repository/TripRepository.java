package com.traveltogether.trip.repository;

import com.traveltogether.trip.entity.Trip;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripRepository extends JpaRepository<Trip, Long> {
    // 초대코드 중복 확인
    boolean existsByInvitationCode(String invitationCode);

}
