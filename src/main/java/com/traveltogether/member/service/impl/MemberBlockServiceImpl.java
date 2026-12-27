package com.traveltogether.member.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.dto.request.CreateMemberBlockRequestDto;
import com.traveltogether.member.dto.response.GetMemberBlockResponseDto;
import com.traveltogether.member.repository.MemberBlockRepository;
import com.traveltogether.member.service.MemberBlockService;
import com.traveltogether.member.service.MemberService;

import lombok.RequiredArgsConstructor;

/** MemberBlockService 구현체 */
@Service
@RequiredArgsConstructor
public class MemberBlockServiceImpl implements MemberBlockService {

	private final MemberBlockRepository memberBlockRepository;
	private final MemberService memberService;

	@Override
	@Transactional
	public void createMemberBlock(Long memberId, CreateMemberBlockRequestDto request) {
		if (request.memberId().equals(memberId)) {
			throw new CustomException(ErrorCode.INVALID_INPUT);
		}
		memberService.getMember(request.memberId());
		memberBlockRepository.insertIfAbsent(memberId, request.memberId(), LocalDateTime.now());
	}

	@Override
	@Transactional(readOnly = true)
	public List<GetMemberBlockResponseDto> getMemberBlocks(Long memberId) {
		return memberBlockRepository.findByMemberIdOrderByIdDesc(memberId).stream()
			.map(GetMemberBlockResponseDto::from)
			.toList();
	}

	@Override
	@Transactional
	public void deleteMemberBlock(Long memberId, Long blockedMemberId) {
		memberBlockRepository.deleteByMemberIdAndBlockedMemberId(memberId, blockedMemberId);
	}

	@Override
	@Transactional
	public void deleteMemberBlocks(Long memberId) {
		memberBlockRepository.deleteByMemberId(memberId);
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Long> getBlockerIds(Long blockedMemberId) {
		return memberBlockRepository.findMemberIdsByBlockedMemberId(blockedMemberId);
	}
}
