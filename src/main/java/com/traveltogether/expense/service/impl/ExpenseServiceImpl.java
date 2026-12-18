package com.traveltogether.expense.service.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;
import com.traveltogether.expense.entity.Expense;
import com.traveltogether.expense.entity.Settlement;
import com.traveltogether.expense.repository.ExpenseRepository;
import com.traveltogether.expense.repository.SettlementRepository;
import com.traveltogether.expense.service.ExpenseService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 예산 입력·수정 구현. 멤버 조회는 trip 도메인의 Service를 거치고 Repository는 직접 쓰지 않는다 */
@Service
@RequiredArgsConstructor
public class ExpenseServiceImpl implements ExpenseService {
	/** 여행 멤버 조회를 맡는 trip 도메인 서비스 */
	private final TripMemberService tripMemberService;
	private final ExpenseRepository expenseRepository;
	private final SettlementRepository settlementRepository;

	/**
	 * 지출 등록 및 정산 자동 분배
	 * 지출을 저장하고, 결제자를 뺀 분담자마다 Settlement(보낼 금액)를 저장한다
	 *
	 * @param memberId 결제자(토큰의 회원)
	 * @param tripId
	 * @param requestDto
	 */
	@Override
	@Transactional
	public Long createExpense(Long memberId, Long tripId, CreateExpenseRequestDto requestDto) {
		// 여행의 현재 멤버만 지출을 등록할 수 있다. 아니면 FORBIDDEN
		TripMember payer = tripMemberService.getActiveTripMember(tripId, memberId);
		int total = requestDto.amount().intValueExact();

		// 분담자 id -> 회원. 요청 순서를 유지해 나머지 금액을 줄 순서를 정한다
		Map<Long, Member> participants = new LinkedHashMap<>();
		Map<Long, Integer> shares = new LinkedHashMap<>();
		splitAmount(payer.getTrip(), total, requestDto.splitWithUserId(), participants, shares);

		Expense expense = expenseRepository.save(Expense.builder()
			.trip(payer.getTrip())
			.member(payer.getMember())
			.coursePlaceId(requestDto.coursePlaceId())
			.title(requestDto.title())
			.amount(total)
			.date(requestDto.date())
			.build());

		// 결제자는 자기 자신에게 보낼 필요가 없고, 0원은 정산할 게 없다
		List<Settlement> settlements = new ArrayList<>();
		shares.forEach((participantId, share) -> {
			if (!participantId.equals(memberId) && share > 0) {
				settlements.add(Settlement.builder()
					.expense(expense)
					.member(participants.get(participantId))
					.amount(share)
					.build());
			}
		});
		settlementRepository.saveAll(settlements);
		return expense.getId();
	}

	/**
	 * 분담자별 금액 계산. 분담자를 생략하면 현재 멤버 전체, 금액을 생략하면 균등 분배한다
	 * 나누어떨어지지 않는 나머지는 앞 순번부터 1원씩 더 낸다. 결과는 participants와 shares에 채운다
	 */
	private void splitAmount(Trip trip, int total, List<SplitRequestDto> splits,
		Map<Long, Member> participants, Map<Long, Integer> shares) {
		Map<Long, Member> activeMembers = new LinkedHashMap<>();
		// trip 도메인을 고치지 않고 Trip의 멤버 목록에서 나가지 않은 멤버만 쓴다
		for (TripMember tripMember : trip.getTripMembers()) {
			if (tripMember.getLeftAt() == null) {
				activeMembers.put(tripMember.getMember().getId(), tripMember.getMember());
			}
		}

		boolean useAll = splits == null || splits.isEmpty();
		List<Long> ids = new ArrayList<>();
		if (useAll) {
			ids.addAll(activeMembers.keySet());
		} else {
			Set<Long> seen = new HashSet<>();
			for (SplitRequestDto split : splits) {
				// 여행 멤버가 아니거나 같은 사람이 두 번 들어오면 거절한다
				if (!activeMembers.containsKey(split.memberId()) || !seen.add(split.memberId())) {
					throw new CustomException(ErrorCode.INVALID_SPLIT_MEMBER);
				}
				ids.add(split.memberId());
			}
		}
		ids.forEach(id -> participants.put(id, activeMembers.get(id)));

		// 금액을 하나라도 보냈다면 모두 보내야 하고, 합계가 지출 금액과 같아야 한다
		boolean useGiven = !useAll && splits.stream().anyMatch(s -> s.amount() != null);
		if (useGiven) {
			// 최대 21억짜리 금액 여러 개를 더해도 넘치지 않도록 long으로 합산한다
			long sum = 0L;
			for (SplitRequestDto split : splits) {
				if (split.amount() == null) {
					throw new CustomException(ErrorCode.INVALID_SPLIT_AMOUNT);
				}
				int share = split.amount().intValueExact();
				shares.put(split.memberId(), share);
				sum += share;
			}
			if (sum != total) {
				throw new CustomException(ErrorCode.INVALID_SPLIT_AMOUNT);
			}
			return;
		}

		int base = total / ids.size();
		int remainder = total % ids.size();
		for (int i = 0; i < ids.size(); i++) {
			shares.put(ids.get(i), i < remainder ? base + 1 : base);
		}
	}

	/**
	 * 여행 본인 예산 입력·수정
	 *
	 * @param memberId
	 * @param tripId
	 * @param budget
	 */
	@Override
	@Transactional
	public int updateBudget(Long memberId, Long tripId, int budget) {
		// 나가지 않은 현재 멤버만 조회된다. 아니면 여기서 FORBIDDEN 예외가 난다
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		// save 호출 없이도 트랜잭션이 끝날 때 변경된 값이 DB에 반영된다(변경 감지)
		tripMember.updateBudget(budget);
		return tripMember.getBudget();
	}

	/**
	 * 여행 본인 예산 조회
	 *
	 * @param memberId
	 * @param tripId
	 */
	@Override
	@Transactional(readOnly = true)
	public int getBudget(Long memberId, Long tripId) {
		return tripMemberService.getActiveTripMember(tripId, memberId).getBudget();
	}
}
