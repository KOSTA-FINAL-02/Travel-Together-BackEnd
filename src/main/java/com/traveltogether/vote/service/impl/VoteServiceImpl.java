package com.traveltogether.vote.service.impl;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.vote.dto.request.CreateVoteChoiceRequestDto;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto.VoteOptionRequest;
import com.traveltogether.vote.dto.request.UpdateVoteRequestDto;
import com.traveltogether.vote.dto.response.GetVoteDetailResponseDto;
import com.traveltogether.vote.dto.response.GetVoteDetailResponseDto.VoteOptionSummary;
import com.traveltogether.vote.dto.response.GetVoteResponseDto;
import com.traveltogether.vote.dto.response.GetVoteResponseDto.VoteOptionResult;
import com.traveltogether.vote.entity.Vote;
import com.traveltogether.vote.entity.VoteChoice;
import com.traveltogether.vote.entity.VoteOption;
import com.traveltogether.vote.enums.VoteType;
import com.traveltogether.vote.event.VoteCreatedEvent;
import com.traveltogether.vote.repository.VoteChoiceRepository;
import com.traveltogether.vote.repository.VoteChoiceRepository.VoteOptionChoiceCount;
import com.traveltogether.vote.repository.VoteChoiceRepository.VoteParticipantCount;
import com.traveltogether.vote.repository.VoteOptionRepository;
import com.traveltogether.vote.repository.VoteRepository;
import com.traveltogether.vote.service.VoteService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class VoteServiceImpl implements VoteService {

	/** end_at이 없을 때 마감까지의 기본 기간(일) */
	private static final int DEFAULT_VOTE_DAYS = 7;
	/** 항목을 받는 투표(PLACE·FREE)의 최소 항목 수 */
	private static final int MIN_OPTION_COUNT = 2;
	private static final String PROS = "찬성";
	private static final String CONS = "반대";

	private final VoteRepository voteRepository;
	private final VoteOptionRepository voteOptionRepository;
	private final VoteChoiceRepository voteChoiceRepository;
	private final TripMemberService tripMemberService;
	private final PlaceService placeService;
	private final ApplicationEventPublisher eventPublisher;

	/**
	 * 투표 생성
	 * PROS_CONS는 항목이 찬성·반대 둘뿐이라 복수 선택을 받지 않고 false로 저장한다
	 */
	@Override
	@Transactional
	public Long createVote(Long memberId, Long tripId, CreateVoteRequestDto requestDto) {
		// 여행의 현재 멤버인지 확인 (아니면 FORBIDDEN)
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);

		LocalDateTime now = LocalDateTime.now();
		LocalDateTime endAt = requestDto.endAt() != null ? requestDto.endAt() : now.plusDays(DEFAULT_VOTE_DAYS);
		if (!endAt.isAfter(now)) {
			throw new CustomException(ErrorCode.INVALID_VOTE_END_AT);
		}

		Place place = requestDto.placeId() != null ? placeService.getPlace(requestDto.placeId()) : null;
		VoteType voteType = requestDto.voteType();
		boolean allowMultiple = voteType != VoteType.PROS_CONS && requestDto.allowMultiple();

		Vote vote = Vote.builder()
			.tripMember(tripMember)
			.place(place)
			.voteType(voteType)
			.title(requestDto.title().strip())
			.description(requestDto.description())
			.allowMultiple(allowMultiple)
			.endAt(endAt)
			.build();

		addOptions(vote, voteType, requestDto.options());

		Long voteId = voteRepository.save(vote).getId();
		eventPublisher.publishEvent(new VoteCreatedEvent(tripId, voteId, memberId,
			tripMember.getMember().getNickname(), vote.getTitle(), voteType));
		return voteId;
	}

	/**
	 * 여행의 투표 목록 조회
	 * 진행 중인 투표를 마감이 가까운 순으로 먼저, 마감된 투표를 최근에 마감된 순으로 뒤에 둔다
	 * 항목, 항목별 득표 수, 내가 고른 항목, 참여 인원은 투표마다 따로 묻지 않고 한 번에 모아 읽는다
	 */
	@Override
	@Transactional(readOnly = true)
	public List<GetVoteResponseDto> getVotes(Long memberId, Long tripId) {
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		// 마감 판단 시각은 득표를 읽기 전에 정한다. 읽은 뒤에 정하면, 읽은 뒤 마감 전에 들어온 재투표가 빠진 득표로
		// 마감·승자를 정해 예전 1위를 승자로 내려줄 수 있다
		LocalDateTime now = LocalDateTime.now();

		List<Vote> votes = voteRepository.findByTripMemberTripId(tripId);
		if (votes.isEmpty()) {
			return List.of();
		}

		List<Long> voteIds = votes.stream().map(Vote::getId).toList();
		// 항목은 sort_order 순으로 읽었으므로 투표별로 묶어도 순서가 유지된다
		Map<Long, List<VoteOption>> optionsByVoteId = voteOptionRepository.findByVoteIdInOrderBySortOrderAsc(voteIds)
			.stream()
			.collect(Collectors.groupingBy(option -> option.getVote().getId()));
		Map<Long, Long> choiceCounts = voteChoiceRepository.countChoicesByVoteIds(voteIds).stream()
			.collect(Collectors.toMap(VoteOptionChoiceCount::getVoteOptionId, VoteOptionChoiceCount::getChoiceCount));
		Set<Long> selectedOptionIds = new HashSet<>(
			voteChoiceRepository.findSelectedOptionIds(voteIds, tripMember.getId()));
		Map<Long, Long> participantCounts = voteChoiceRepository.countParticipantsByVoteIds(voteIds).stream()
			.collect(Collectors.toMap(VoteParticipantCount::getVoteId, VoteParticipantCount::getParticipantCount));
		// "3/4"의 분모. 지금 여행에 남아 있는 멤버 수다
		long memberCount = tripMemberService.getActiveTripMembers(tripId).size();

		return sortForList(votes, now).stream()
			.map(vote -> GetVoteResponseDto.of(vote, now, participantCounts.getOrDefault(vote.getId(), 0L),
				memberCount, toOptionResults(optionsByVoteId.getOrDefault(vote.getId(), List.of()), choiceCounts,
					selectedOptionIds, vote.isEnded(now))))
			.toList();
	}

	/**
	 * 투표 상세 조회
	 * 항목별 득표 수, 내가 고른 항목, 참여 인원(한 명이 여러 항목을 골라도 1명)을 함께 내려준다
	 */
	@Override
	@Transactional(readOnly = true)
	public GetVoteDetailResponseDto getVote(Long memberId, Long tripId, Long voteId) {
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		// 마감 판단 시각은 선택을 읽기 전에 정한다. 목록 조회와 같은 이유다
		LocalDateTime now = LocalDateTime.now();
		Vote vote = getVoteEntity(tripId, voteId);

		List<VoteOption> options = voteOptionRepository.findByVoteIdOrderBySortOrderAsc(voteId);
		List<VoteChoice> choices = voteChoiceRepository.findByVoteOptionVoteId(voteId);

		Map<Long, Long> choiceCounts = choices.stream()
			.collect(Collectors.groupingBy(choice -> choice.getVoteOption().getId(), Collectors.counting()));
		Set<Long> selectedOptionIds = choices.stream()
			.filter(choice -> choice.getTripMember().getId().equals(tripMember.getId()))
			.map(choice -> choice.getVoteOption().getId())
			.collect(Collectors.toSet());
		long participantCount = choices.stream().map(choice -> choice.getTripMember().getId()).distinct().count();

		List<VoteOptionSummary> optionSummaries = options.stream()
			.map(option -> VoteOptionSummary.of(option, choiceCounts.getOrDefault(option.getId(), 0L),
				selectedOptionIds.contains(option.getId())))
			.toList();

		return GetVoteDetailResponseDto.of(vote, memberId, now, participantCount, optionSummaries);
	}

	/**
	 * 투표 제목·설명 수정
	 */
	@Override
	@Transactional
	public void updateVote(Long memberId, Long tripId, Long voteId, UpdateVoteRequestDto requestDto) {
		Vote vote = getVoteOfCreator(memberId, tripId, voteId);
		vote.update(requestDto.title().strip(), trimToNull(requestDto.description()));
	}

	/**
	 * 투표 삭제
	 * 선택 → 항목 → 투표 순으로 지운다. 선택을 지우면 영속성 컨텍스트가 비워지므로 투표를 다시 읽어 지우고,
	 * 항목은 투표의 cascade로 함께 지워진다
	 * 투표하기와 같은 투표 잠금을 먼저 잡는다. 잠그지 않으면 선택을 지운 뒤 진행 중이던 투표하기가 선택을 새로 저장해,
	 * 항목을 지울 때 외래 키에 걸려 삭제가 실패한다
	 */
	@Override
	@Transactional
	public void deleteVote(Long memberId, Long tripId, Long voteId) {
		tripMemberService.getActiveTripMember(tripId, memberId);
		checkCreator(getVoteEntityWithLock(tripId, voteId), memberId);
		voteChoiceRepository.deleteByVoteId(voteId);
		voteRepository.deleteById(voteId);
	}

	/**
	 * 투표하기
	 * 이 멤버가 이 투표에서 고른 항목을 모두 지운 뒤 새로 고른 항목을 저장한다
	 * 투표 행을 잠근 뒤 지우고 저장한다. 잠그지 않으면 같은 멤버가 동시에 낸 두 요청이 서로의 선택을 못 보고 둘 다 저장되어,
	 * 단일 선택 투표에도 선택이 두 개 남는다
	 */
	@Override
	@Transactional
	public void createVoteChoices(Long memberId, Long tripId, Long voteId, CreateVoteChoiceRequestDto requestDto) {
		TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
		Vote vote = getVoteEntityWithLock(tripId, voteId);

		if (vote.isEnded(LocalDateTime.now())) {
			throw new CustomException(ErrorCode.VOTE_ENDED);
		}

		List<Long> optionIds = requestDto.voteOptionIds();
		// 같은 항목을 두 번 보낸 경우
		if (new HashSet<>(optionIds).size() != optionIds.size()) {
			throw new CustomException(ErrorCode.INVALID_VOTE_OPTION);
		}
		if (!vote.isAllowMultiple() && optionIds.size() > 1) {
			throw new CustomException(ErrorCode.MULTIPLE_CHOICE_NOT_ALLOWED);
		}

		// 이 투표의 항목이 아닌 id가 있으면 거절한다
		Map<Long, VoteOption> optionById = vote.getVoteOptions().stream()
			.collect(Collectors.toMap(VoteOption::getId, Function.identity()));
		List<VoteOption> chosenOptions = optionIds.stream()
			.map(optionId -> {
				VoteOption option = optionById.get(optionId);
				if (option == null) {
					throw new CustomException(ErrorCode.INVALID_VOTE_OPTION);
				}
				return option;
			})
			.toList();

		voteChoiceRepository.deleteByVoteIdAndTripMemberId(voteId, tripMember.getId());
		voteChoiceRepository.saveAll(chosenOptions.stream()
			.map(option -> VoteChoice.of(option, tripMember))
			.toList());
	}

	/**
	 * 수정할 투표를 불러온다
	 * 여행의 현재 멤버가 아니면 FORBIDDEN, 만든 사람이 아니면 NOT_VOTE_CREATOR
	 */
	private Vote getVoteOfCreator(Long memberId, Long tripId, Long voteId) {
		tripMemberService.getActiveTripMember(tripId, memberId);
		Vote vote = getVoteEntity(tripId, voteId);
		checkCreator(vote, memberId);
		return vote;
	}

	/** 만든 사람이 아니면 NOT_VOTE_CREATOR */
	private void checkCreator(Vote vote, Long memberId) {
		if (!vote.isCreatedBy(memberId)) {
			throw new CustomException(ErrorCode.NOT_VOTE_CREATOR);
		}
	}

	/**
	 * 경로의 여행에 속한 투표를 잠그고 불러온다. 투표하기와 삭제에서 쓴다
	 * 없거나 다른 여행의 투표면 VOTE_NOT_FOUND다
	 */
	private Vote getVoteEntityWithLock(Long tripId, Long voteId) {
		return voteRepository.findWithLockByIdAndTripMemberTripId(voteId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.VOTE_NOT_FOUND));
	}

	/**
	 * 경로의 여행에 속한 투표를 만든 사람까지 불러온다
	 * 없거나 다른 여행의 투표면 VOTE_NOT_FOUND다. 다른 여행에 그 투표가 있다는 것도 알리지 않으려고 403이 아닌 404로 한다
	 */
	private Vote getVoteEntity(Long tripId, Long voteId) {
		return voteRepository.findByIdAndTripMemberTripId(voteId, tripId)
			.orElseThrow(() -> new CustomException(ErrorCode.VOTE_NOT_FOUND));
	}

	/** 진행 중인 투표(마감 임박 순) 뒤에 마감된 투표(최근 마감 순)를 둔다 */
	private List<Vote> sortForList(List<Vote> votes, LocalDateTime now) {
		Stream<Vote> ongoing = votes.stream()
			.filter(vote -> !vote.isEnded(now))
			.sorted(Comparator.comparing(Vote::getEndAt));
		Stream<Vote> ended = votes.stream()
			.filter(vote -> vote.isEnded(now))
			.sorted(Comparator.comparing(Vote::getEndAt).reversed());
		return Stream.concat(ongoing, ended).toList();
	}

	/**
	 * 한 투표의 항목별 결과를 만든다
	 * 이긴 항목은 마감된 투표에서만 정한다. 최다 득표 항목이 여럿이면 모두 이긴 항목이고, 아무도 투표하지 않았으면 없다
	 */
	private List<VoteOptionResult> toOptionResults(List<VoteOption> options, Map<Long, Long> choiceCounts,
		Set<Long> selectedOptionIds, boolean isEnded) {
		long maxCount = options.stream()
			.mapToLong(option -> choiceCounts.getOrDefault(option.getId(), 0L))
			.max()
			.orElse(0L);

		return options.stream()
			.map(option -> {
				long choiceCount = choiceCounts.getOrDefault(option.getId(), 0L);
				boolean isWinner = isEnded && maxCount > 0 && choiceCount == maxCount;
				return VoteOptionResult.of(option, choiceCount, selectedOptionIds.contains(option.getId()), isWinner);
			})
			.toList();
	}

	/** 투표 종류에 맞게 항목을 붙인다 */
	private void addOptions(Vote vote, VoteType voteType, List<VoteOptionRequest> options) {
		if (voteType == VoteType.PROS_CONS) {
			vote.addOption(null, PROS);
			vote.addOption(null, CONS);
			return;
		}

		if (options == null || options.size() < MIN_OPTION_COUNT) {
			throw new CustomException(ErrorCode.INVALID_VOTE_OPTION);
		}

		if (voteType == VoteType.PLACE) {
			// 장소 항목은 장소가 있어야 하고 같은 장소를 두 번 넣을 수 없다
			Set<Long> placeIds = new HashSet<>();
			for (VoteOptionRequest option : options) {
				if (option.placeId() == null || !placeIds.add(option.placeId())) {
					throw new CustomException(ErrorCode.INVALID_VOTE_OPTION);
				}
				vote.addOption(placeService.getPlace(option.placeId()), trimToNull(option.content()));
			}
			return;
		}

		// FREE: 글 항목은 비어 있을 수 없다
		for (VoteOptionRequest option : options) {
			String content = trimToNull(option.content());
			if (content == null) {
				throw new CustomException(ErrorCode.INVALID_VOTE_OPTION);
			}
			vote.addOption(null, content);
		}
	}

	private String trimToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.strip();
	}
}
