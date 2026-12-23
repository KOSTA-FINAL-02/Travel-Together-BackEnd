package com.traveltogether.trip.repository;

import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.enums.TripRole;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripMemberRepository extends JpaRepository<TripMember, Long> {

    /**
     * 여러 여행의 현재 멤버를 회원정보까지 불러오기
     */
    @EntityGraph(attributePaths = "member")
    List<TripMember>findByTripInAndLeftAtIsNull(List<Trip> trips);

    /**
     * 여행에 참여중인 여행 멤버 조회
     * @param tripId
     * @return
     */
    @EntityGraph(attributePaths = "member")
    List<TripMember> findByTripIdAndLeftAtIsNull(Long tripId);

    /**
     * 멤버가 여행의 멤버인지 확인 - 수정용(엔티티가 필요한경우)
     */
    Optional<TripMember> findByTripIdAndMemberIdAndLeftAtIsNull(Long tripId, Long memberId);

    /**
     * 멤버가 여행의 멤버인지 확인 - 참여용(확인만)
     */
    boolean existsByTripIdAndMemberIdAndLeftAtIsNull(Long tripId, Long memberId);

    /**
     * 멤버가 참여 중인 모든 여행의 여행 멤버 - 회원 탈퇴용
     */
    List<TripMember> findByMemberIdAndLeftAtIsNull(Long memberId);

    /**
     * 나간 이력이 있는지 확인 - 참여용
     */
    boolean existsByTripIdAndMemberIdAndLeftAtIsNotNull(Long tripId, Long memberId);

}
