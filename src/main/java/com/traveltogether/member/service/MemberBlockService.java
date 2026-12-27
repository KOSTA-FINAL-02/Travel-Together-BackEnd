package com.traveltogether.member.service;

import java.util.List;
import java.util.Set;

import com.traveltogether.member.dto.request.CreateMemberBlockRequestDto;
import com.traveltogether.member.dto.response.GetMemberBlockResponseDto;

/**
 * 회원 차단. 한 방향이고, 차단당한 회원에게 알리지 않는다.
 * 후기와 채팅은 서버가 거르지 않고 앱이 차단 목록으로 숨긴다(실시간 채팅은 여행방 모두에게 같은 메시지가 간다).
 * 서버는 채팅 푸시만 뺀다
 */
public interface MemberBlockService {

	/** 차단. 이미 차단했어도 성공한다. 나 자신이면 INVALID_INPUT, 없는 회원이면 MEMBER_NOT_FOUND */
	void createMemberBlock(Long memberId, CreateMemberBlockRequestDto request);

	/** 내가 차단한 목록. 최근에 차단한 순서 */
	List<GetMemberBlockResponseDto> getMemberBlocks(Long memberId);

	/** 차단 해제. 차단하지 않은 회원이어도 성공한다 */
	void deleteMemberBlock(Long memberId, Long blockedMemberId);

	/** 탈퇴할 때 내가 한 차단을 모두 지운다. 나를 향한 차단은 내 글이 남으므로 지우지 않는다 */
	void deleteMemberBlocks(Long memberId);

	/** 이 회원을 차단한 회원들의 id */
	Set<Long> getBlockerIds(Long blockedMemberId);
}
