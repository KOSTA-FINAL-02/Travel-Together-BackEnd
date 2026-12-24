package com.traveltogether.expense.service.impl;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.expense.dto.response.GetSettlementResponseDto;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.event.SettlementCompletedEvent;
import com.traveltogether.expense.repository.ExpenseRepository;
import com.traveltogether.expense.repository.SettlementRepository;
import com.traveltogether.expense.service.SettlementService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;

import lombok.RequiredArgsConstructor;

/** 정산 목록 조회, 완료·되돌리기 구현 */
@Service
@RequiredArgsConstructor
public class SettlementServiceImpl implements SettlementService {

	/** 여행 멤버 확인을 맡는 trip 도메인 서비스 */
	private final TripMemberService tripMemberService;
	private final SettlementRepository settlementRepository;
	/** 정산 처리 중 지출이 삭제되지 않게 지출 행을 잠글 때 쓴다 */
	private final ExpenseRepository expenseRepository;
	private final ApplicationEventPublisher eventPublisher;

	@Override
	@Transactional(readOnly = true)
	public List<GetSettlementResponseDto> getSettlements(Long memberId, Long tripId) {
		tripMemberService.getActiveTripMember(tripId, memberId);

		// 상대 id로 묶는다. LinkedHashMap이라 조회 순서(지출 날짜순)에서 먼저 나온 상대가 앞에 온다
		return settlementRepository.findAllByTripIdAndMemberId(tripId, memberId).stream()
			.collect(Collectors.groupingBy(settlement -> getCounterpart(memberId, settlement).getId(),
				LinkedHashMap::new, Collectors.toList()))
			.values().stream()
			.map(settlements -> GetSettlementResponseDto.of(memberId,
				getCounterpart(memberId, settlements.getFirst()), settlements))
			.toList();
	}

	@Override
	@Transactional
	public void updateSettlement(Long memberId, Long tripId, Long targetMemberId, boolean completed) {
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		// 자기 자신과는 정산이 없다. 본인 지출 행을 잠그기 전에 거절한다
		if (memberId.equals(targetMemberId)) {
			throw new CustomException(ErrorCode.SETTLEMENT_NOT_FOUND);
		}
		// 정산을 읽기 전에 잠가야 그 사이에 지출이 삭제되지 않는다
		Set<Long> lockedExpenseIds = expenseRepository
			.findAllByTripIdAndMemberIdInForUpdate(tripId, List.of(memberId, targetMemberId))
			.stream()
			.map(Expense::getId)
			.collect(Collectors.toSet());
		// 잠금을 기다리는 사이 여행에서 나가거나 강퇴됐을 수 있어 다시 확인한다
		tripMemberService.getActiveTripMember(tripId, memberId);

		List<Settlement> withTarget = settlementRepository.findAllByTripIdAndMemberId(tripId, memberId).stream()
			.filter(settlement -> getCounterpart(memberId, settlement).getId().equals(targetMemberId))
			// 잠근 뒤에 등록된 지출은 삭제와 순서를 맞출 수 없어 이번 처리에서 뺀다
			.filter(settlement -> lockedExpenseIds.contains(settlement.getExpense().getId()))
			.toList();
		if (withTarget.isEmpty()) {
			throw new CustomException(ErrorCode.SETTLEMENT_NOT_FOUND);
		}
		// 나간 상대와의 완료를 되돌리면 다시 완료할 수 없는 상황이 생길 수 있어, 되돌리기는 상대도 확인한다
		if (!completed) {
			tripMemberService.getActiveTripMember(tripId, targetMemberId);
		}

		// 나간 상대는 다시 참여할 수 없어 자기가 받을 행을 확인할 수 없다. 그때는 남은 사람이 양방향을 모두 닫는다
		boolean targetLeft = completed && tripMemberService.getActiveTripMembers(tripId).stream()
			.noneMatch(member -> member.getMember().getId().equals(targetMemberId));
		// 돈은 방향별로 따로 보내므로, 상대가 있으면 받은 사람이 자기가 받을 행만 바꾼다
		List<Settlement> scope = targetLeft ? withTarget : withTarget.stream()
			.filter(settlement -> isReceive(memberId, settlement))
			.toList();
		if (scope.isEmpty()) {
			throw new CustomException(ErrorCode.FORBIDDEN);
		}
		// 완료면 미완료 행, 되돌리기면 완료 행만 바꾼다
		List<Settlement> targets = scope.stream()
			.filter(settlement -> (settlement.getEndedAt() == null) == completed)
			.toList();
		if (completed) {
			LocalDateTime now = LocalDateTime.now();
			targets.forEach(settlement -> settlement.settle(now));
			// 이미 모두 완료된 요청을 다시 보낸 경우에는 바뀐 것이 없으므로 알리지 않는다
			// 나간 상대에게는 알림을 보내지 않는다
			if (!targetLeft && !targets.isEmpty()) {
				eventPublisher.publishEvent(new SettlementCompletedEvent(tripId, memberId,
					tripMember.getMember().getNickname(), targetMemberId,
					targets.stream().mapToLong(Settlement::getAmount).sum()));
			}
		} else {
			// 예전 상계 완료는 양방향 행에 같은 완료일을 남겼다. 한쪽만 풀면 총액이 미지급으로 보이므로 함께 푼다
			Set<LocalDateTime> endedAts = targets.stream().map(Settlement::getEndedAt).collect(Collectors.toSet());
			// 같은 시각에 닫힌 행끼리 묶어 순액을 따진다. 순액이 마이너스인 묶음은 상계에서 돈을 보낸 쪽이라 풀지 않는다
			// endedAts로 먼저 거른다. groupingBy는 키가 null이면 예외가 난다
			List<Settlement> reopened = withTarget.stream()
				.filter(settlement -> endedAts.contains(settlement.getEndedAt()))
				.collect(Collectors.groupingBy(Settlement::getEndedAt))
				.values().stream()
				.filter(group -> group.stream()
					.mapToLong(settlement -> isReceive(memberId, settlement)
						? settlement.getAmount() : -settlement.getAmount())
					.sum() >= 0)
				.flatMap(List::stream)
				.toList();
			// 되돌릴 완료 행은 있는데 풀 수 있는 묶음이 없을 때만 거절한다. 완료 행이 없으면 그대로 성공한다
			if (!targets.isEmpty() && reopened.isEmpty()) {
				throw new CustomException(ErrorCode.FORBIDDEN);
			}
			reopened.forEach(Settlement::cancelSettle);
		}
	}

	/** 결제자가 나면 내가 받을 행이다 */
	private boolean isReceive(Long memberId, Settlement settlement) {
		return settlement.getExpense().getMember().getId().equals(memberId);
	}

	/** 내가 결제자면 상대는 보내는 사람이고, 아니면 결제자다 */
	private Member getCounterpart(Long memberId, Settlement settlement) {
		Member payer = settlement.getExpense().getMember();
		return payer.getId().equals(memberId) ? settlement.getMember() : payer;
	}
}
