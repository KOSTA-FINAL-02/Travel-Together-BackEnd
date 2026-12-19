package com.traveltogether.expense.service.impl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.traveltogether.course.service.CoursePlaceService;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto;
import com.traveltogether.expense.dto.request.CreateExpenseRequestDto.SplitRequestDto;
import com.traveltogether.expense.dto.request.UpdateExpenseRequestDto;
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

/** 지출 등록·예산 입력·수정 구현. 다른 도메인(trip, course)의 데이터는 Service를 거치고 Repository는 직접 쓰지 않는다 */
@Service
@RequiredArgsConstructor
public class ExpenseServiceImpl implements ExpenseService {
	/** 여행 멤버 조회를 맡는 trip 도메인 서비스 */
	private final TripMemberService tripMemberService;
	private final ExpenseRepository expenseRepository;
	private final SettlementRepository settlementRepository;
	/** 코스 장소가 이 여행의 것인지 확인하는 course 도메인 서비스 */
	private final CoursePlaceService coursePlaceService;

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

		// 코스 장소를 연결했다면 이 여행에 속한 장소여야 한다. 없거나 다른 여행의 장소면 COURSE_PLACE_NOT_FOUND
		if (requestDto.coursePlaceId() != null) {
			coursePlaceService.getCoursePlace(tripId, requestDto.coursePlaceId());
		}

		// 1. 현재 멤버 기준으로 분담자를 검증하고, 2. 분담자별 금액을 계산한다
		Map<Long, Member> activeMembers = getActiveMembers(tripId);
		List<SplitRequestDto> splits = requestDto.splitWithUserId();
		List<Long> splitMemberIds = getSplitMemberIds(splits, activeMembers.keySet());
		Map<Long, Integer> shares = calculateShares(total, splits, splitMemberIds);

		Expense expense = expenseRepository.save(Expense.builder()
			.trip(payer.getTrip())
			.member(payer.getMember())
			.coursePlaceId(requestDto.coursePlaceId())
			.title(requestDto.title())
			.amount(total)
			.date(requestDto.date())
			.build());

		// 결제자는 자기 자신에게 보낼 필요가 없고, 0원은 정산할 게 없다
		saveSettlements(expense, memberId, activeMembers, shares);
		return expense.getId();
	}

	/**
	 * 지출 수정 및 정산 재분배
	 * 여행이 시작된 이후에도 수정은 허용한다. 결제자 본인만 수정할 수 있다
	 */
	@Override
	@Transactional
	public Long updateExpense(Long memberId, Long tripId, Long expenseId, UpdateExpenseRequestDto requestDto) {
		tripMemberService.getActiveTripMember(tripId, memberId);
		// 동일 지출에 대한 동시 수정이 정산 행을 섞지 않도록 부모 지출 행을 잠근다
		Expense expense = getExpenseInTripForUpdate(tripId, expenseId);
		validatePayer(expense, memberId);

		int total = requestDto.amount().intValueExact();

		// 코스 장소를 연결했다면 이 여행에 속한 장소여야 한다
		if (requestDto.coursePlaceId() != null) {
			coursePlaceService.getCoursePlace(tripId, requestDto.coursePlaceId());
		}

		// 분담자 검증 및 금액 계산
		Map<Long, Member> activeMembers = getActiveMembers(tripId);
		List<SplitRequestDto> splits = requestDto.splitWithUserId();
		List<Long> splitMemberIds = getSplitMemberIds(splits, activeMembers.keySet());
		Map<Long, Integer> shares = calculateShares(total, splits, splitMemberIds);

		expense.update(requestDto.coursePlaceId(), requestDto.title(), total, requestDto.date());

		// 기존 정산 내역을 지우고 변경된 분담 내역으로 다시 저장한다
		settlementRepository.deleteByExpenseId(expenseId);
		saveSettlements(expense, memberId, activeMembers, shares);
		return expense.getId();
	}

	/**
	 * 지출 삭제
	 * 여행이 시작된 이후(오늘 >= startDate)에는 삭제할 수 없다. 결제자 본인만 삭제할 수 있다
	 */
	@Override
	@Transactional
	public void deleteExpense(Long memberId, Long tripId, Long expenseId) {
		tripMemberService.getActiveTripMember(tripId, memberId);
		Expense expense = getExpenseInTripForUpdate(tripId, expenseId);
		validatePayer(expense, memberId);

		// 여행이 이미 시작된 경우 수정만 가능하고 삭제는 허용하지 않는다
		if (isTripStarted(expense.getTrip())) {
			throw new CustomException(ErrorCode.CANNOT_DELETE_EXPENSE);
		}

		settlementRepository.deleteByExpenseId(expenseId);
		expenseRepository.delete(expense);
	}

	/** 특정 여행에 속한 지출을 비관적 쓰기 락으로 조회. 없으면 EXPENSE_NOT_FOUND */
	private Expense getExpenseInTripForUpdate(Long tripId, Long expenseId) {
		return expenseRepository.findByIdAndTripIdForUpdate(expenseId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.EXPENSE_NOT_FOUND));
	}

	/** 결제자 본인 여부 검증 */
	private void validatePayer(Expense expense, Long memberId) {
		if (!expense.getMember().getId().equals(memberId)) {
			throw new CustomException(ErrorCode.FORBIDDEN);
		}
	}

	/** 여행 시작 여부 확인 (시작일이 지정되어 있고 오늘이 시작일 이상이면 진행 중) */
	private boolean isTripStarted(Trip trip) {
		return trip.getStartDate() != null && !LocalDate.now().isBefore(trip.getStartDate());
	}

	/** 결제자 본인 몫과 0원을 제외한 정산 내역을 저장한다 */
	private void saveSettlements(Expense expense, Long payerId, Map<Long, Member> activeMembers,
		Map<Long, Integer> shares) {
		List<Settlement> settlements = new ArrayList<>();
		shares.forEach((splitMemberId, share) -> {
			if (!splitMemberId.equals(payerId) && share > 0) {
				settlements.add(Settlement.builder()
					.expense(expense)
					.member(activeMembers.get(splitMemberId))
					.amount(share)
					.build());
			}
		});
		// 결제자 본인만 분담하면 정산 행이 없으므로 저장 호출을 생략한다
		if (!settlements.isEmpty()) {
			settlementRepository.saveAll(settlements);
		}
	}

	/** 여행에서 나가지 않은 현재 멤버(회원 id -> 회원). trip 도메인의 Service로 조회한다 */
	private Map<Long, Member> getActiveMembers(Long tripId) {
		Map<Long, Member> activeMembers = new LinkedHashMap<>();
		for (TripMember tripMember : tripMemberService.getActiveTripMembers(tripId)) {
			activeMembers.put(tripMember.getMember().getId(), tripMember.getMember());
		}
		return activeMembers;
	}

	/**
	 * 분담자 회원 id 목록(요청 순서 유지). 분담자를 생략하면 현재 멤버 전체다
	 * 요청한 분담자가 현재 멤버에 없거나 중복이면 INVALID_SPLIT_MEMBER 예외가 난다
	 */
	private List<Long> getSplitMemberIds(List<SplitRequestDto> splits, Set<Long> activeMemberIds) {
		if (splits == null || splits.isEmpty()) {
			return new ArrayList<>(activeMemberIds);
		}
		List<Long> splitMemberIds = splits.stream().map(SplitRequestDto::memberId).toList();
		boolean hasNonMember = !activeMemberIds.containsAll(splitMemberIds);
		boolean hasDuplicate = new HashSet<>(splitMemberIds).size() != splitMemberIds.size();
		if (hasNonMember || hasDuplicate) {
			throw new CustomException(ErrorCode.INVALID_SPLIT_MEMBER);
		}
		return splitMemberIds;
	}

	/** 분담자별 금액(회원 id -> 금액). 금액을 하나도 안 보냈으면 균등 분배, 보냈으면 그 금액을 쓴다 */
	private Map<Long, Integer> calculateShares(int total, List<SplitRequestDto> splits, List<Long> splitMemberIds) {
		boolean hasGivenAmount = splits != null && splits.stream().anyMatch(split -> split.amount() != null);
		return hasGivenAmount ? useGivenShares(total, splits) : divideEqually(total, splitMemberIds);
	}

	/** 요청한 금액을 그대로 쓴다. 모두 보내야 하고 합계가 지출 금액과 같아야 한다 */
	private Map<Long, Integer> useGivenShares(int total, List<SplitRequestDto> splits) {
		Map<Long, Integer> shares = new LinkedHashMap<>();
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
		return shares;
	}

	/** 균등 분배. 나누어떨어지지 않는 나머지는 앞 순번부터 1원씩 더 낸다 */
	private Map<Long, Integer> divideEqually(int total, List<Long> splitMemberIds) {
		Map<Long, Integer> shares = new LinkedHashMap<>();
		int base = total / splitMemberIds.size();
		int remainder = total % splitMemberIds.size();
		for (int i = 0; i < splitMemberIds.size(); i++) {
			shares.put(splitMemberIds.get(i), i < remainder ? base + 1 : base);
		}
		return shares;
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
