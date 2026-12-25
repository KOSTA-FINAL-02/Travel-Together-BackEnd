package com.traveltogether.vote.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.vote.dto.request.CreateVoteChoiceRequestDto;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto;
import com.traveltogether.vote.dto.request.CreateVoteRequestDto.VoteOptionRequest;
import com.traveltogether.vote.dto.request.UpdateVoteRequestDto;
import com.traveltogether.vote.dto.response.GetVoteResponseDto;
import com.traveltogether.vote.dto.response.GetVoteResponseDto.VoteOptionResult;
import com.traveltogether.vote.entity.Vote;
import com.traveltogether.vote.entity.VoteOption;
import com.traveltogether.vote.enums.VoteType;
import com.traveltogether.vote.event.VoteCreatedEvent;
import com.traveltogether.vote.repository.VoteChoiceRepository;
import com.traveltogether.vote.repository.VoteChoiceRepository.VoteOptionChoiceCount;
import com.traveltogether.vote.repository.VoteChoiceRepository.VoteParticipantCount;
import com.traveltogether.vote.repository.VoteOptionRepository;
import com.traveltogether.vote.repository.VoteRepository;
import com.traveltogether.vote.service.VoteService;

/** 투표 서비스 테스트. 레포지토리와 다른 도메인 서비스는 mock으로 대체한다 */
class VoteServiceImplTest {

	private static final Long TRIP_ID = 1L;
	private static final Long CREATOR_ID = 10L;
	private static final Long OTHER_ID = 20L;
	private static final Long VOTE_ID = 100L;

	private final VoteRepository voteRepository = mock(VoteRepository.class);
	private final VoteOptionRepository voteOptionRepository = mock(VoteOptionRepository.class);
	private final VoteChoiceRepository voteChoiceRepository = mock(VoteChoiceRepository.class);
	private final TripMemberService tripMemberService = mock(TripMemberService.class);
	private final PlaceService placeService = mock(PlaceService.class);
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final VoteService voteService = new VoteServiceImpl(voteRepository, voteOptionRepository,
		voteChoiceRepository, tripMemberService, placeService, eventPublisher);

	private TripMember creator;
	private TripMember other;

	@BeforeEach
	void setUp() {
		Trip trip = Trip.builder().tripName("부산").duration(2).invitationCode("code").build();
		ReflectionTestUtils.setField(trip, "id", TRIP_ID);
		creator = tripMember(trip, CREATOR_ID, 1000L);
		other = tripMember(trip, OTHER_ID, 2000L);
		when(tripMemberService.getActiveTripMember(TRIP_ID, CREATOR_ID)).thenReturn(creator);
		when(tripMemberService.getActiveTripMember(TRIP_ID, OTHER_ID)).thenReturn(other);
		when(voteRepository.save(any(Vote.class))).thenAnswer(invocation -> invocation.getArgument(0));
	}

	/** 찬성·반대 투표는 항목을 서버가 만들고, 복수 선택은 false, 마감은 기본 7일 뒤다 */
	@Test
	void createVoteProsConsTest() {
		CreateVoteRequestDto request = new CreateVoteRequestDto(" 여기 갈까? ", VoteType.PROS_CONS, null, null, null,
			true, List.of(new VoteOptionRequest("무시됨", null)));

		voteService.createVote(CREATOR_ID, TRIP_ID, request);

		Vote saved = captureSavedVote();
		assertThat(saved.getTitle()).isEqualTo("여기 갈까?");
		assertThat(saved.isAllowMultiple()).isFalse();
		assertThat(saved.getVoteOptions()).extracting(VoteOption::getContent).containsExactly("찬성", "반대");
		assertThat(saved.getVoteOptions()).extracting(VoteOption::getSortOrder).containsExactly(0, 1);
		assertThat(saved.getEndAt()).isCloseTo(LocalDateTime.now().plusDays(7), within(1, ChronoUnit.MINUTES));
		verify(eventPublisher).publishEvent(new VoteCreatedEvent(TRIP_ID, saved.getId(), CREATOR_ID,
			creator.getMember().getNickname(), "여기 갈까?", VoteType.PROS_CONS));
	}

	/** 자유 투표는 보낸 글을 순서대로 항목으로 만든다 */
	@Test
	void createVoteFreeTest() {
		CreateVoteRequestDto request = new CreateVoteRequestDto("저녁 메뉴", VoteType.FREE, "골라 주세요", null,
			LocalDateTime.now().plusDays(1), true,
			List.of(new VoteOptionRequest("회", null), new VoteOptionRequest(" 돼지국밥 ", null)));

		voteService.createVote(CREATOR_ID, TRIP_ID, request);

		Vote saved = captureSavedVote();
		assertThat(saved.isAllowMultiple()).isTrue();
		assertThat(saved.getVoteOptions()).extracting(VoteOption::getContent).containsExactly("회", "돼지국밥");
	}

	/** 자유 투표 항목이 2개 미만이거나 글이 비어 있으면 INVALID_VOTE_OPTION이다 */
	@Test
	void createVoteFreeInvalidOptionTest() {
		assertErrorCode(() -> voteService.createVote(CREATOR_ID, TRIP_ID, freeVote(List.of(
			new VoteOptionRequest("회", null)))), ErrorCode.INVALID_VOTE_OPTION);
		assertErrorCode(() -> voteService.createVote(CREATOR_ID, TRIP_ID, freeVote(List.of(
			new VoteOptionRequest("회", null), new VoteOptionRequest(" ", null)))), ErrorCode.INVALID_VOTE_OPTION);
		verify(voteRepository, never()).save(any());
	}

	/** 장소 투표 항목에 장소가 없거나 같은 장소가 두 번 있으면 INVALID_VOTE_OPTION이다 */
	@Test
	void createVotePlaceInvalidOptionTest() {
		assertErrorCode(() -> voteService.createVote(CREATOR_ID, TRIP_ID, placeVote(List.of(
			new VoteOptionRequest(null, 1L), new VoteOptionRequest("장소 없음", null)))), ErrorCode.INVALID_VOTE_OPTION);
		assertErrorCode(() -> voteService.createVote(CREATOR_ID, TRIP_ID, placeVote(List.of(
			new VoteOptionRequest(null, 1L), new VoteOptionRequest(null, 1L)))), ErrorCode.INVALID_VOTE_OPTION);
		verify(voteRepository, never()).save(any());
	}

	/** 마감 시각이 지금보다 앞이면 INVALID_VOTE_END_AT이다 */
	@Test
	void createVotePastEndAtTest() {
		CreateVoteRequestDto request = new CreateVoteRequestDto("투표", VoteType.PROS_CONS, null, null,
			LocalDateTime.now().minusMinutes(1), false, null);

		assertErrorCode(() -> voteService.createVote(CREATOR_ID, TRIP_ID, request), ErrorCode.INVALID_VOTE_END_AT);
	}

	/** 여행 멤버가 아니면 FORBIDDEN이다 */
	@Test
	void createVoteNotMemberTest() {
		when(tripMemberService.getActiveTripMember(TRIP_ID, 99L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertErrorCode(() -> voteService.createVote(99L, TRIP_ID, freeVote(List.of())), ErrorCode.FORBIDDEN);
	}

	/**
	 * 목록은 진행 중(마감 임박 순) 뒤에 마감된 투표(최근 마감 순)를 두고,
	 * 항목별 득표 수와 내 선택을 내려준다. 이긴 항목은 마감된 투표에서만, 동점이면 모두, 0표면 없다
	 */
	@Test
	void getVotesTest() {
		LocalDateTime now = LocalDateTime.now();
		Vote ongoingLater = listVote(100L, now.plusDays(2), 501L, 502L);
		Vote ongoingSooner = listVote(101L, now.plusHours(1), 511L, 512L);
		Vote endedRecently = listVote(102L, now.minusHours(1), 521L, 522L, 523L);
		Vote endedLongAgo = listVote(103L, now.minusDays(1), 531L, 532L);
		List<Vote> votes = List.of(ongoingLater, endedRecently, ongoingSooner, endedLongAgo);
		when(voteRepository.findByTripMemberTripId(TRIP_ID)).thenReturn(votes);
		when(voteOptionRepository.findByVoteIdInOrderBySortOrderAsc(anyCollection()))
			.thenReturn(votes.stream().flatMap(vote -> vote.getVoteOptions().stream()).toList());
		when(voteChoiceRepository.countChoicesByVoteIds(anyCollection())).thenReturn(List.of(
			choiceCount(501L, 1L), choiceCount(502L, 2L), choiceCount(521L, 2L), choiceCount(522L, 2L),
			choiceCount(523L, 1L)));
		when(voteChoiceRepository.findSelectedOptionIds(anyCollection(), any())).thenReturn(List.of(501L, 523L));
		when(voteChoiceRepository.countParticipantsByVoteIds(anyCollection())).thenReturn(List.of(
			participantCount(100L, 3L), participantCount(102L, 4L)));
		when(tripMemberService.getActiveTripMembers(TRIP_ID)).thenReturn(List.of(creator, other,
			mock(TripMember.class), mock(TripMember.class)));

		List<GetVoteResponseDto> result = voteService.getVotes(OTHER_ID, TRIP_ID);

		assertThat(result).extracting(GetVoteResponseDto::voteId).containsExactly(101L, 100L, 102L, 103L);
		assertThat(result).extracting(GetVoteResponseDto::memberCount).containsOnly(4L);
		assertThat(result).extracting(GetVoteResponseDto::participantCount).containsExactly(0L, 3L, 4L, 0L);
		assertThat(result).extracting(GetVoteResponseDto::isVoted).containsExactly(false, true, true, false);

		// 진행 중: 득표 수와 내 선택은 있고 이긴 항목은 없다
		assertThat(result.get(1).options()).extracting(VoteOptionResult::choiceCount).containsExactly(1L, 2L);
		assertThat(result.get(1).options()).extracting(VoteOptionResult::isSelected).containsExactly(true, false);
		assertThat(result.get(1).options()).extracting(VoteOptionResult::isWinner).containsExactly(false, false);
		// 마감, 동점: 최다 득표 항목 둘 다 이긴 항목이다
		assertThat(result.get(2).options()).extracting(VoteOptionResult::isWinner).containsExactly(true, true, false);
		// 마감, 0표: 이긴 항목이 없다
		assertThat(result.get(3).options()).extracting(VoteOptionResult::choiceCount).containsExactly(0L, 0L);
		assertThat(result.get(3).options()).extracting(VoteOptionResult::isWinner).containsExactly(false, false);
	}

	/** 없는 투표는 VOTE_NOT_FOUND다 */
	@Test
	void getVoteNotFoundTest() {
		when(voteRepository.findByIdAndTripMemberTripId(VOTE_ID, TRIP_ID)).thenReturn(Optional.empty());

		assertErrorCode(() -> voteService.getVote(CREATOR_ID, TRIP_ID, VOTE_ID), ErrorCode.VOTE_NOT_FOUND);
	}

	/** 다른 여행의 투표 id로 요청하면 그 여행의 멤버여도 모든 API가 VOTE_NOT_FOUND다 */
	@Test
	void voteOfOtherTripTest() {
		Long otherTripId = 2L;
		when(tripMemberService.getActiveTripMember(otherTripId, OTHER_ID)).thenReturn(other);
		when(voteRepository.findByIdAndTripMemberTripId(VOTE_ID, otherTripId)).thenReturn(Optional.empty());
		when(voteRepository.findWithLockByIdAndTripMemberTripId(VOTE_ID, otherTripId)).thenReturn(Optional.empty());

		assertErrorCode(() -> voteService.getVote(OTHER_ID, otherTripId, VOTE_ID), ErrorCode.VOTE_NOT_FOUND);
		assertErrorCode(() -> voteService.updateVote(OTHER_ID, otherTripId, VOTE_ID,
			new UpdateVoteRequestDto("제목", null)), ErrorCode.VOTE_NOT_FOUND);
		assertErrorCode(() -> voteService.deleteVote(OTHER_ID, otherTripId, VOTE_ID), ErrorCode.VOTE_NOT_FOUND);
		assertErrorCode(() -> voteService.createVoteChoices(OTHER_ID, otherTripId, VOTE_ID,
			new CreateVoteChoiceRequestDto(List.of(501L))), ErrorCode.VOTE_NOT_FOUND);
		verify(voteRepository, never()).deleteById(any());
		verify(voteChoiceRepository, never()).saveAll(anyList());
	}

	/** 여행 멤버가 아니면 투표가 있는지 보기 전에 FORBIDDEN이다 */
	@Test
	void getVoteNotMemberTest() {
		when(tripMemberService.getActiveTripMember(TRIP_ID, 99L)).thenThrow(new CustomException(ErrorCode.FORBIDDEN));

		assertErrorCode(() -> voteService.getVote(99L, TRIP_ID, VOTE_ID), ErrorCode.FORBIDDEN);
		verify(voteRepository, never()).findByIdAndTripMemberTripId(any(), any());
	}

	/** 만든 사람은 제목·설명을 바꿀 수 있다. 빈 설명은 null로 저장한다 */
	@Test
	void updateVoteTest() {
		Vote vote = savedVote(false, LocalDateTime.now().plusDays(1));

		voteService.updateVote(CREATOR_ID, TRIP_ID, VOTE_ID, new UpdateVoteRequestDto("새 제목", " "));

		assertThat(vote.getTitle()).isEqualTo("새 제목");
		assertThat(vote.getDescription()).isNull();
	}

	/** 만든 사람이 아니면 수정·삭제 모두 NOT_VOTE_CREATOR다 */
	@Test
	void updateAndDeleteVoteNotCreatorTest() {
		savedVote(false, LocalDateTime.now().plusDays(1));

		assertErrorCode(() -> voteService.updateVote(OTHER_ID, TRIP_ID, VOTE_ID, new UpdateVoteRequestDto("제목", null)),
			ErrorCode.NOT_VOTE_CREATOR);
		assertErrorCode(() -> voteService.deleteVote(OTHER_ID, TRIP_ID, VOTE_ID), ErrorCode.NOT_VOTE_CREATOR);
		verify(voteRepository, never()).deleteById(any());
	}

	/** 삭제는 투표하기와 같은 투표 잠금을 먼저 잡고, 선택을 지운 뒤 투표를 지운다 */
	@Test
	void deleteVoteTest() {
		savedVote(false, LocalDateTime.now().plusDays(1));

		voteService.deleteVote(CREATOR_ID, TRIP_ID, VOTE_ID);

		InOrder order = inOrder(voteChoiceRepository, voteRepository);
		order.verify(voteRepository).findWithLockByIdAndTripMemberTripId(VOTE_ID, TRIP_ID);
		order.verify(voteChoiceRepository).deleteByVoteId(VOTE_ID);
		order.verify(voteRepository).deleteById(VOTE_ID);
	}

	/** 투표하면 투표를 잠근 뒤 이전 선택을 지우고 새로 고른 항목을 저장한다 */
	@Test
	void createVoteChoicesTest() {
		savedVote(true, LocalDateTime.now().plusDays(1));

		voteService.createVoteChoices(OTHER_ID, TRIP_ID, VOTE_ID, new CreateVoteChoiceRequestDto(List.of(501L, 502L)));

		InOrder order = inOrder(voteRepository, voteChoiceRepository);
		order.verify(voteRepository).findWithLockByIdAndTripMemberTripId(VOTE_ID, TRIP_ID);
		order.verify(voteChoiceRepository).deleteByVoteIdAndTripMemberId(VOTE_ID, other.getId());
		order.verify(voteChoiceRepository).saveAll(anyList());
	}

	/** 복수 선택이 아닌 투표에 여러 항목을 보내면 MULTIPLE_CHOICE_NOT_ALLOWED다 */
	@Test
	void createVoteChoicesMultipleNotAllowedTest() {
		savedVote(false, LocalDateTime.now().plusDays(1));

		assertErrorCode(() -> voteService.createVoteChoices(OTHER_ID, TRIP_ID, VOTE_ID,
			new CreateVoteChoiceRequestDto(List.of(501L, 502L))), ErrorCode.MULTIPLE_CHOICE_NOT_ALLOWED);
	}

	/** 이 투표의 항목이 아니거나 같은 항목을 두 번 보내면 INVALID_VOTE_OPTION이고 저장하지 않는다 */
	@Test
	void createVoteChoicesInvalidOptionTest() {
		savedVote(true, LocalDateTime.now().plusDays(1));

		assertErrorCode(() -> voteService.createVoteChoices(OTHER_ID, TRIP_ID, VOTE_ID,
			new CreateVoteChoiceRequestDto(List.of(999L))), ErrorCode.INVALID_VOTE_OPTION);
		assertErrorCode(() -> voteService.createVoteChoices(OTHER_ID, TRIP_ID, VOTE_ID,
			new CreateVoteChoiceRequestDto(List.of(501L, 501L))), ErrorCode.INVALID_VOTE_OPTION);
		verify(voteChoiceRepository, never()).saveAll(anyList());
	}

	/** 마감된 투표에는 투표할 수 없다 */
	@Test
	void createVoteChoicesEndedTest() {
		savedVote(false, LocalDateTime.now().minusMinutes(1));

		assertErrorCode(() -> voteService.createVoteChoices(OTHER_ID, TRIP_ID, VOTE_ID,
			new CreateVoteChoiceRequestDto(List.of(501L))), ErrorCode.VOTE_ENDED);
	}

	private TripMember tripMember(Trip trip, Long memberId, Long tripMemberId) {
		Member member = Member.builder().email(memberId + "@test.com").password("pw").nickname("닉" + memberId).build();
		ReflectionTestUtils.setField(member, "id", memberId);
		TripMember tripMember = TripMember.createGuest(trip, member);
		ReflectionTestUtils.setField(tripMember, "id", tripMemberId);
		return tripMember;
	}

	/** 만든 사람이 creator이고 항목 id가 501, 502인 투표를 조회되게 한다 */
	private Vote savedVote(boolean allowMultiple, LocalDateTime endAt) {
		Vote vote = Vote.builder().tripMember(creator).voteType(VoteType.FREE).title("투표").description("설명")
			.allowMultiple(allowMultiple).endAt(endAt).build();
		ReflectionTestUtils.setField(vote, "id", VOTE_ID);
		vote.addOption(null, "A");
		vote.addOption(null, "B");
		ReflectionTestUtils.setField(vote.getVoteOptions().get(0), "id", 501L);
		ReflectionTestUtils.setField(vote.getVoteOptions().get(1), "id", 502L);
		when(voteRepository.findByIdAndTripMemberTripId(VOTE_ID, TRIP_ID)).thenReturn(Optional.of(vote));
		when(voteRepository.findWithLockByIdAndTripMemberTripId(VOTE_ID, TRIP_ID)).thenReturn(Optional.of(vote));
		return vote;
	}

	/** 목록 테스트용 투표. 항목 글은 항목 id다 */
	private Vote listVote(Long voteId, LocalDateTime endAt, Long... optionIds) {
		Vote vote = Vote.builder().tripMember(creator).voteType(VoteType.FREE).title("투표" + voteId)
			.allowMultiple(false).endAt(endAt).build();
		ReflectionTestUtils.setField(vote, "id", voteId);
		for (Long optionId : optionIds) {
			vote.addOption(null, String.valueOf(optionId));
			ReflectionTestUtils.setField(vote.getVoteOptions().getLast(), "id", optionId);
		}
		return vote;
	}

	private VoteOptionChoiceCount choiceCount(Long voteOptionId, Long count) {
		return new VoteOptionChoiceCount() {
			@Override
			public Long getVoteOptionId() {
				return voteOptionId;
			}

			@Override
			public Long getChoiceCount() {
				return count;
			}
		};
	}

	private VoteParticipantCount participantCount(Long voteId, Long count) {
		return new VoteParticipantCount() {
			@Override
			public Long getVoteId() {
				return voteId;
			}

			@Override
			public Long getParticipantCount() {
				return count;
			}
		};
	}

	private CreateVoteRequestDto freeVote(List<VoteOptionRequest> options) {
		return new CreateVoteRequestDto("투표", VoteType.FREE, null, null, null, false, options);
	}

	private CreateVoteRequestDto placeVote(List<VoteOptionRequest> options) {
		return new CreateVoteRequestDto("투표", VoteType.PLACE, null, null, null, false, options);
	}

	private Vote captureSavedVote() {
		ArgumentCaptor<Vote> captor = ArgumentCaptor.forClass(Vote.class);
		verify(voteRepository).save(captor.capture());
		return captor.getValue();
	}

	private void assertErrorCode(Runnable action, ErrorCode errorCode) {
		assertThatThrownBy(action::run)
			.isInstanceOfSatisfying(CustomException.class, e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
	}
}
