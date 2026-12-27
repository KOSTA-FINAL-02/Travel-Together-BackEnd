package com.traveltogether.member.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.member.entity.MemberBlock;

/** 차단 저장·조회 */
public interface MemberBlockRepository extends JpaRepository<MemberBlock, Long> {

	/** 차단을 저장한다. 이미 차단했으면 그대로 둔다. 같은 요청이 동시에 와도 실패하지 않게 한 문장으로 처리한다 */
	@Modifying
	@Query(value = """
		INSERT INTO member_block (member_id, blocked_member_id, created_at, updated_at)
		VALUES (:memberId, :blockedMemberId, :now, :now)
		ON CONFLICT (member_id, blocked_member_id) DO NOTHING
		""", nativeQuery = true)
	void insertIfAbsent(@Param("memberId") Long memberId, @Param("blockedMemberId") Long blockedMemberId,
		@Param("now") LocalDateTime now);

	/** 내가 차단한 목록. 최근에 차단한 순서이고 차단당한 회원을 함께 불러온다 */
	@EntityGraph(attributePaths = "blockedMember")
	List<MemberBlock> findByMemberIdOrderByIdDesc(Long memberId);

	/** 이 회원을 차단한 회원들의 id */
	@Query("SELECT b.member.id FROM MemberBlock b WHERE b.blockedMember.id = :blockedMemberId")
	Set<Long> findMemberIdsByBlockedMemberId(@Param("blockedMemberId") Long blockedMemberId);

	@Modifying
	@Query("DELETE FROM MemberBlock b WHERE b.member.id = :memberId AND b.blockedMember.id = :blockedMemberId")
	void deleteByMemberIdAndBlockedMemberId(@Param("memberId") Long memberId,
		@Param("blockedMemberId") Long blockedMemberId);

	@Modifying
	@Query("DELETE FROM MemberBlock b WHERE b.member.id = :memberId")
	void deleteByMemberId(@Param("memberId") Long memberId);
}
