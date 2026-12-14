package com.traveltogether.member.service;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.dto.request.CreateMemberRequest;
import com.traveltogether.member.dto.request.LoginMemberRequest;
import com.traveltogether.member.dto.response.LoginMemberResponse;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.repository.MemberRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MemberService {

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;

	@Transactional
	public void createMember(CreateMemberRequest request) {
		String email = normalize(request.email());
		if (memberRepository.existsByEmail(email)) {
			throw new CustomException(ErrorCode.DUPLICATE_EMAIL);
		}
		Member member = Member.builder()
			.email(email)
			.password(passwordEncoder.encode(request.password()))
			.nickname(request.nickname())
			.build();
		try {
			memberRepository.saveAndFlush(member);
		} catch (DataIntegrityViolationException exception) {
			// 같은 이메일이 동시에 가입한 경우 UNIQUE 제약에 걸린다.
			throw new CustomException(ErrorCode.DUPLICATE_EMAIL);
		}
	}

	@Transactional(readOnly = true)
	public LoginMemberResponse login(LoginMemberRequest request) {
		return memberRepository.findByEmail(normalize(request.email()))
			.filter(member -> passwordEncoder.matches(request.password(), member.getPassword()))
			.map(LoginMemberResponse::from)
			.orElseThrow(() -> new CustomException(ErrorCode.LOGIN_FAILED));
	}

	private String normalize(String email) {
		return email.toLowerCase(Locale.ROOT);
	}
}
