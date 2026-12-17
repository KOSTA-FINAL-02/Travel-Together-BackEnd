package com.traveltogether.trip.repository;

import com.traveltogether.trip.entity.TripMember;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripMemberRepository extends JpaRepository<TripMember, Long> {

}
