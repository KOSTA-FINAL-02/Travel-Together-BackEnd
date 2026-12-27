package com.traveltogether.member.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.member.entity.AppleRevocation;

/** 끊어야 할 Apple 연결 저장·조회 */
public interface AppleRevocationRepository extends JpaRepository<AppleRevocation, Long> {

	/** 끝난 작업을 지운다. 탈퇴 직후 실행과 재시도가 겹쳐 이미 지워졌어도 실패하지 않게 한 문장으로 처리한다 */
	@Transactional
	@Modifying
	@Query("DELETE FROM AppleRevocation r WHERE r.id = :id")
	void deleteRevocation(@Param("id") Long id);
}
