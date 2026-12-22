package com.traveltogether.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.traveltogether.member.entity.Member;

/** 회원 저장·조회 */
public interface MemberRepository extends JpaRepository<Member, Long> {

	/** 이메일 중복 확인 */
	boolean existsByEmail(String email);

	/** 로그인할 때 이메일로 회원 조회 */
	Optional<Member> findByEmail(String email);

	/** 카카오로 로그인할 때 카카오 회원번호로 회원 조회 */
	Optional<Member> findByKakaoId(Long kakaoId);
}
