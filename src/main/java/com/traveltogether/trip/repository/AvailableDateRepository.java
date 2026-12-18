package com.traveltogether.trip.repository;

import com.traveltogether.trip.entity.AvailableDate;
import com.traveltogether.trip.entity.TripMember;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AvailableDateRepository extends JpaRepository<AvailableDate, Long> {

    /**
     * 여행 멤버의 가능 날짜 전체 삭제
     * @param tripMember
     */
    void deleteByTripMember(TripMember tripMember);

    /**
     * 여행 멤버들의 가능 날짜 전체 조회
     */
    List<AvailableDate> findByTripMemberInOrderByDateAsc(List<TripMember> tripMembers);

}
