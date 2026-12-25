package com.traveltogether.notification.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.notification.entity.Notification;
import com.traveltogether.notification.enums.NotificationType;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

	@EntityGraph(attributePaths = "trip")
	List<Notification> findByMemberIdOrderByIdDesc(Long memberId, Limit limit);

	@EntityGraph(attributePaths = "trip")
	List<Notification> findByMemberIdAndIdLessThanOrderByIdDesc(Long memberId, Long beforeId, Limit limit);

	Optional<Notification> findByIdAndMemberId(Long id, Long memberId);

	/** 안 읽은 알림만 바꿔 처음 읽은 시각을 유지한다. 엔티티를 거치지 않으므로 수정 시각도 직접 바꾼다 */
	@Modifying
	@Query("""
		UPDATE Notification n SET n.readAt = :now, n.updatedAt = :now
		WHERE n.member.id = :memberId AND n.trip.id = :tripId AND n.notificationType = :type AND n.readAt IS NULL""")
	void readByTripIdAndType(@Param("memberId") Long memberId, @Param("tripId") Long tripId,
		@Param("type") NotificationType type, @Param("now") LocalDateTime now);

	@Modifying
	@Query("DELETE FROM Notification n WHERE n.trip.id = :tripId AND n.member.id = :memberId")
	void deleteByTripIdAndMemberId(@Param("tripId") Long tripId, @Param("memberId") Long memberId);
}
