package com.traveltogether.member.service.impl;

import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberRequestDto;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.response.LoginMemberResponseDto;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.member.service.MemberService;

import lombok.RequiredArgsConstructor;

/** MemberService 구현체 */
@Service
@RequiredArgsConstructor
public class MemberServiceImpl implements MemberService {

	/** Member.email 컬럼 길이와 같아야 한다. */
	private static final int MAX_EMAIL_LENGTH = 254;

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtProvider jwtProvider;

	// ponytail: 이메일 소유 확인 없이 바로 가입시킨다. 남의 이메일로 먼저 가입하면 실제 주인은 가입할 수 없다.
	// 메일 인증(email_verified 컬럼, 인증 토큰, SMTP)은 ERD 수정과 팀 합의 후 추가한다. README의 "알려진 한계" 참고.
	/** 이메일 중복을 확인하고 비밀번호를 암호화해 저장한 뒤 회원 id를 반환한다 */
	@Override
	@Transactional
	public Long signUp(CreateMemberRequestDto request) {
		String email = normalize(request.email());
		// 소문자로 바꾸면 길어지는 글자가 있어, 입력 검증을 통과해도 컬럼 길이를 넘을 수 있다.
		if (email.length() > MAX_EMAIL_LENGTH) {
			throw new CustomException(ErrorCode.INVALID_INPUT);
		}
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
		return member.getId();
	}

	/** 이메일과 비밀번호가 맞으면 액세스 토큰을 발급한다. 어느 쪽이 틀렸는지는 알려 주지 않는다 */
	@Override
	@Transactional(readOnly = true)
	public LoginMemberResponseDto login(LoginMemberRequestDto request) {
		return memberRepository.findByEmail(normalize(request.email()))
			.filter(member -> passwordEncoder.matches(request.password(), member.getPassword()))
			.map(member -> LoginMemberResponseDto.of(member, jwtProvider.createAccessToken(member.getId(), member.getEmail())))
			.orElseThrow(() -> new CustomException(ErrorCode.LOGIN_FAILED));
	}

	/**
	 * 프로필 수정
	 *
	 * @param memberId
	 * @param requestDto
	 */
	@Override
	@Transactional
	public Long updateMember(Long memberId, UpdateMemberRequestDto requestDto) {
		// 회원 유효한지
		Member member = getMember(memberId);

		member.update(requestDto.nickname(), requestDto.memberName(), requestDto.bankCode(), requestDto.accountNum());
		return member.getId();
	}

	/**
	 * 비밀번호 변경
	 *
	 * @param memberId
	 * @param requestDto
	 */
	@Override
	@Transactional
	public Long updatePassword(Long memberId, UpdateMemberPasswordRequestDto requestDto) {
		// 회원 유효한지
		Member member = getMember(memberId);

		// 현재 비밀번호가 맞는지
		if (!passwordEncoder.matches(requestDto.currentPassword(), member.getPassword())) {
			throw new CustomException(ErrorCode.WRONG_PASSWORD);
		}

		member.updatePassword(passwordEncoder.encode(requestDto.newPassword()));
		return member.getId();
	}

	/** 이메일을 소문자로 통일한다 */
	private String normalize(String email) {
		return email.toLowerCase(Locale.ROOT);
	}

	/** id로 회원을 조회한다. 없으면 MEMBER_NOT_FOUND */
	@Override
	@Transactional(readOnly = true)
	public Member getMember(Long id){
		return memberRepository.findById(id).orElseThrow(() -> new CustomException(ErrorCode.MEMBER_NOT_FOUND));
	}

}
