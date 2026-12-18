package com.traveltogether.trip.repository;

import com.traveltogether.trip.entity.AvailableDate;
import com.traveltogether.trip.entity.TripMember;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvailableDateRepository extends JpaRepository<AvailableDate, Long> {
    void deleteByTripMember(TripMember tripMember);

}
