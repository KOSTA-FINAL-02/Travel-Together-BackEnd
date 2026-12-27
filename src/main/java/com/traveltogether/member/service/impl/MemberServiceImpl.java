package com.traveltogether.member.service.impl;

import com.traveltogether.member.dto.request.UpdateMemberPasswordRequestDto;
import com.traveltogether.member.dto.request.UpdateMemberRequestDto;
import java.util.Locale;
import java.util.Objects;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.client.AppleClient;
import com.traveltogether.member.client.AppleClient.AppleAccount;
import com.traveltogether.member.client.KakaoClient;
import com.traveltogether.member.dto.request.CreateMemberRequestDto;
import com.traveltogether.member.dto.request.LoginAppleMemberRequestDto;
import com.traveltogether.member.dto.request.LoginKakaoMemberRequestDto;
import com.traveltogether.member.dto.request.LoginMemberRequestDto;
import com.traveltogether.member.dto.request.LogoutMemberRequestDto;
import com.traveltogether.member.dto.request.ReissueTokenRequestDto;
import com.traveltogether.member.dto.response.GetMemberResponseDto;
import com.traveltogether.member.dto.response.LoginMemberResponseDto;
import com.traveltogether.member.dto.response.ReissueTokenResponseDto;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.event.MemberPasswordChangedEvent;
import com.traveltogether.member.repository.MemberRepository;
import com.traveltogether.member.repository.RefreshTokenRepository;
import com.traveltogether.global.security.JwtProvider;
import com.traveltogether.global.validation.ProfanityFilter;
import com.traveltogether.member.service.MemberService;

import lombok.RequiredArgsConstructor;

/** MemberService 구현체 */
@Service
@RequiredArgsConstructor
public class MemberServiceImpl implements MemberService {

	/** Member.email 컬럼 길이와 같아야 한다. */
	private static final int MAX_EMAIL_LENGTH = 254;

	/** Member.nickname 컬럼 길이와 같아야 한다. */
	private static final int MAX_NICKNAME_LENGTH = 20;

	/** 카카오나 Apple에서 이름을 받지 못했을 때 쓰는 닉네임 */
	private static final String DEFAULT_NICKNAME = "여행자";

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtProvider jwtProvider;
	private final KakaoClient kakaoClient;
	private final AppleClient appleClient;
	private final RefreshTokenRepository refreshTokenRepository;
	private final ApplicationEventPublisher eventPublisher;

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

	/**
	 * 이메일과 비밀번호가 맞으면 토큰을 발급한다. 어느 쪽이 틀렸는지는 알려 주지 않는다.
	 * 비밀번호를 확인한 뒤에 회원 행을 잠근다. 먼저 잠그면 틀린 비밀번호를 반복해 보내는 것만으로 그 회원의 요청이 밀린다.
	 */
	@Override
	@Transactional
	public LoginMemberResponseDto login(LoginMemberRequestDto request) {
		Member member = memberRepository.findByEmail(normalize(request.email()))
			.filter(found -> passwordEncoder.matches(request.password(), found.getPassword()))
			.orElseThrow(() -> new CustomException(ErrorCode.LOGIN_FAILED));
		// 확인하는 사이 비밀번호가 바뀌었으면 옛 비밀번호로 새 토큰을 받지 못하게 한다
		String currentPassword = memberRepository.findPasswordByIdForUpdate(member.getId()).orElse(null);
		if (!Objects.equals(currentPassword, member.getPassword())) {
			throw new CustomException(ErrorCode.LOGIN_FAILED);
		}
		return createLoginResponse(member);
	}

	/**
	 * 카카오 토큰을 확인하고 카카오 회원번호로 로그인시킨다. 처음 온 회원번호면 가입시킨다.
	 * DB를 한 번 조회하면 요청이 끝날 때까지 연결을 잡고 있다(open-in-view 기본 설정).
	 * 카카오 응답을 기다리는 동안 연결을 잡지 않도록 카카오 호출을 모두 끝낸 뒤 조회하고, @Transactional도 붙이지 않는다.
	 */
	@Override
	public LoginMemberResponseDto loginKakao(LoginKakaoMemberRequestDto request) {
		Long kakaoId = kakaoClient.fetchKakaoId(request.accessToken());
		String kakaoNickname = kakaoClient.fetchNickname(request.accessToken());
		Member member = memberRepository.findByKakaoId(kakaoId)
			.orElseGet(() -> createKakaoMember(kakaoId, kakaoNickname));
		return createLoginResponse(member);
	}

	/** 카카오 회원을 저장한다. 이메일과 비밀번호는 비워 둔다 */
	private Member createKakaoMember(Long kakaoId, String kakaoNickname) {
		Member member = Member.builder()
			.kakaoId(kakaoId)
			.nickname(toNickname(kakaoNickname))
			.build();
		try {
			return memberRepository.saveAndFlush(member);
		} catch (DataIntegrityViolationException exception) {
			// 같은 사람의 첫 로그인이 동시에 들어오면 UNIQUE 제약에 걸린다. 먼저 저장된 회원으로 로그인시킨다.
			return memberRepository.findByKakaoId(kakaoId).orElseThrow(() -> exception);
		}
	}

	/**
	 * Apple 인증 코드를 확인하고 Apple 회원번호로 로그인시킨다. 처음 온 회원번호면 가입시킨다.
	 * 카카오 로그인과 같은 이유로 Apple 호출을 끝낸 뒤 DB를 조회하고, @Transactional도 붙이지 않는다.
	 */
	@Override
	public LoginMemberResponseDto loginApple(LoginAppleMemberRequestDto request) {
		AppleAccount account = appleClient.fetchAccount(request.authorizationCode());
		Member member = memberRepository.findByAppleId(account.appleId())
			.map(found -> {
				memberRepository.updateAppleRefreshToken(account.appleId(), account.refreshToken());
				return found;
			})
			.orElseGet(() -> createAppleMember(account, request.name()));
		return createLoginResponse(member);
	}

	/** Apple 회원을 저장한다. 이메일과 비밀번호는 비워 둔다 */
	private Member createAppleMember(AppleAccount account, String name) {
		Member member = Member.builder()
			.appleId(account.appleId())
			.appleRefreshToken(account.refreshToken())
			.nickname(toNickname(name))
			.build();
		try {
			return memberRepository.saveAndFlush(member);
		} catch (DataIntegrityViolationException exception) {
			// 같은 사람의 첫 로그인이 동시에 들어오면 UNIQUE 제약에 걸린다. 먼저 저장된 회원으로 로그인시킨다.
			return memberRepository.findByAppleId(account.appleId()).orElseThrow(() -> exception);
		}
	}

	/** 카카오 닉네임이나 Apple 이름을 컬럼 길이에 맞춘다. 없거나 부적절하면 기본 닉네임을 쓴다. 이모지가 반으로 잘리지 않게 코드 포인트로 센다 */
	private String toNickname(String name) {
		if (name == null || name.isBlank() || ProfanityFilter.contains(name)) {
			return DEFAULT_NICKNAME;
		}
		String nickname = name.strip();
		if (nickname.codePointCount(0, nickname.length()) <= MAX_NICKNAME_LENGTH) {
			return nickname;
		}
		return nickname.substring(0, nickname.offsetByCodePoints(0, MAX_NICKNAME_LENGTH));
	}

	/** 액세스 토큰과 리프레시 토큰을 발급해 로그인 응답을 만든다 */
	private LoginMemberResponseDto createLoginResponse(Member member) {
		return LoginMemberResponseDto.of(member, jwtProvider.createAccessToken(member.getId(), member.getEmail()),
			refreshTokenRepository.create(member.getId()));
	}

	/**
	 * 리프레시 토큰을 한 번 쓰고 버린 뒤 두 토큰을 새로 발급한다. 무효이거나 회원이 없으면 INVALID_REFRESH_TOKEN.
	 * 토큰을 쓰기 전에 회원 행을 잠가, 비밀번호 변경이 토큰을 모두 지운 뒤에 새 토큰이 저장되지 않게 한다
	 */
	@Override
	@Transactional
	public ReissueTokenResponseDto reissueToken(ReissueTokenRequestDto request) {
		refreshTokenRepository.findMemberId(request.refreshToken())
			.ifPresent(memberRepository::findPasswordByIdForUpdate);
		Member member = refreshTokenRepository.consume(request.refreshToken())
			.flatMap(memberRepository::findById)
			// 탈퇴와 겹친 로그인이 토큰을 남길 수 있다
			.filter(found -> !found.isWithdrawn())
			.orElseThrow(() -> new CustomException(ErrorCode.INVALID_REFRESH_TOKEN));
		return createTokens(member);
	}

	/** 두 토큰을 새로 발급한다 */
	private ReissueTokenResponseDto createTokens(Member member) {
		return ReissueTokenResponseDto.of(jwtProvider.createAccessToken(member.getId(), member.getEmail()),
			refreshTokenRepository.create(member.getId()));
	}

	/** 이 기기의 리프레시 토큰을 지운다. 이미 발급된 액세스 토큰은 만료될 때까지 유효하다 */
	@Override
	public void logout(LogoutMemberRequestDto request) {
		refreshTokenRepository.consume(request.refreshToken());
	}

	/**
	 * 내 정보 조회
	 *
	 * @param memberId
	 */
	@Override
	@Transactional(readOnly = true)
	public GetMemberResponseDto getMyInfo(Long memberId) {
		return GetMemberResponseDto.from(getMember(memberId));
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
		// 탈퇴와 겹치면 지운 계좌가 다시 저장되므로 회원 행을 먼저 잠근다
		if (!lockMember(memberId)) {
			throw new CustomException(ErrorCode.UNAUTHORIZED);
		}
		Member member = getMember(memberId);

		member.update(requestDto.nickname(), requestDto.memberName(), requestDto.bankCode(), requestDto.accountNum());
		return member.getId();
	}

	/**
	 * 정산 계좌 삭제
	 *
	 * @param memberId
	 */
	@Override
	@Transactional
	public void deleteAccount(Long memberId) {
		getMember(memberId).deleteAccount();
	}

	/**
	 * 비밀번호 변경
	 *
	 * @param memberId
	 * @param requestDto
	 */
	@Override
	@Transactional
	public ReissueTokenResponseDto updatePassword(Long memberId, UpdateMemberPasswordRequestDto requestDto) {
		// 진행 중인 로그인·재발급이 끝난 뒤에 토큰을 지우도록 회원 행을 먼저 잠근다
		memberRepository.findPasswordByIdForUpdate(memberId);

		// 회원 유효한지
		Member member = getMember(memberId);

		// 현재 비밀번호가 맞는지
		if (!passwordEncoder.matches(requestDto.currentPassword(), member.getPassword())) {
			throw new CustomException(ErrorCode.WRONG_PASSWORD);
		}

		member.updatePassword(passwordEncoder.encode(requestDto.newPassword()));
		eventPublisher.publishEvent(new MemberPasswordChangedEvent(memberId));
		// 다른 기기는 다시 로그인하게 하고, 지금 기기에는 새 토큰을 준다. Redis가 실패하면 비밀번호 변경도 되돌아간다
		refreshTokenRepository.deleteAll(memberId);
		return createTokens(member);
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

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public boolean lockMember(Long memberId) {
		memberRepository.findPasswordByIdForUpdate(memberId);
		// 없는 회원은 예외 대신 false를 돌려, 호출하는 쪽의 기존 에러 코드를 유지한다
		return memberRepository.findById(memberId).filter(member -> !member.isWithdrawn()).isPresent();
	}
}
