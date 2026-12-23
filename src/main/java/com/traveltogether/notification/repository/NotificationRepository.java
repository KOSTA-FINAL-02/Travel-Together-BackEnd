package com.traveltogether.notification.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.notification.entity.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	@EntityGraph(attributePaths = "trip")
	List<Notification> findByMemberIdOrderByIdDesc(Long memberId, Limit limit);

	@EntityGraph(attributePaths = "trip")
	List<Notification> findByMemberIdAndIdLessThanOrderByIdDesc(Long memberId, Long beforeId, Limit limit);

	Optional<Notification> findByIdAndMemberId(Long id, Long memberId);

	@Modifying
	@Query("DELETE FROM Notification n WHERE n.trip.id = :tripId AND n.member.id = :memberId")
	void deleteByTripIdAndMemberId(@Param("tripId") Long tripId, @Param("memberId") Long memberId);
}
