package com.traveltogether.notification.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.notification.entity.PushToken;

public interface PushTokenRepository extends JpaRepository<PushToken, Long> {

	/** 토큰을 저장한다. 이미 있으면 주인을 이 회원으로 바꾼다. 같은 토큰이 동시에 와도 실패하지 않게 한 문장으로 처리한다 */
	@Modifying
	@Query(value = """
		INSERT INTO push_token (member_id, token, created_at, updated_at)
		VALUES (:memberId, :token, :now, :now)
		ON CONFLICT (token) DO UPDATE SET member_id = EXCLUDED.member_id, updated_at = EXCLUDED.updated_at
		""", nativeQuery = true)
	void upsert(@Param("memberId") Long memberId, @Param("token") String token, @Param("now") LocalDateTime now);

	List<PushToken> findByMemberIdIn(Collection<Long> memberIds);

	@Modifying
	@Query("DELETE FROM PushToken p WHERE p.token = :token AND p.member.id = :memberId")
	void deleteByTokenAndMemberId(@Param("token") String token, @Param("memberId") Long memberId);

	@Modifying
	@Query("DELETE FROM PushToken p WHERE p.member.id = :memberId")
	void deleteByMemberId(@Param("memberId") Long memberId);

	/** 발송한 뒤 다시 등록된 토큰은 살아 있는 토큰이므로 지우지 않는다 */
	@Modifying
	@Query("DELETE FROM PushToken p WHERE p.token = :token AND p.updatedAt <= :sentAt")
	void deleteUnregistered(@Param("token") String token, @Param("sentAt") LocalDateTime sentAt);
}
