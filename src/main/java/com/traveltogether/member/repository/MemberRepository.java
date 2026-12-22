package com.traveltogether.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.traveltogether.member.entity.Member;

/** 회원 저장·조회 */
public interface MemberRepository extends JpaRepository<Member, Long> {

	/** 이메일 중복 확인 */
	boolean existsByEmail(String email);

	/** 로그인할 때 이메일로 회원 조회 */
	Optional<Member> findByEmail(String email);

	/** 카카오로 로그인할 때 카카오 회원번호로 회원 조회 */
	Optional<Member> findByKakaoId(Long kakaoId);

	/**
	 * 회원 행을 트랜잭션이 끝날 때까지 잠그고 지금 저장된 비밀번호를 읽는다. 카카오 회원이거나 회원이 없으면 비어 있다.
	 * 엔티티로 조회하면 먼저 읽어 둔 옛 값이 나올 수 있어 컬럼만 읽는다.
	 * 회원을 참조하는 행(여행 멤버, 지출 등)의 등록은 막지 않도록 FOR NO KEY UPDATE로 잠근다.
	 */
	@Query(value = "SELECT password FROM member WHERE member_id = :memberId FOR NO KEY UPDATE", nativeQuery = true)
	Optional<String> findPasswordByIdForUpdate(@Param("memberId") Long memberId);
}
