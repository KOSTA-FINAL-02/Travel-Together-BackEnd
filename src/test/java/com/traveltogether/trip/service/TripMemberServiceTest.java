package com.traveltogether.trip.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.dto.request.UpdateChatNotificationRequestDto;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.enums.TripRole;
import com.traveltogether.trip.event.TripMemberLeftEvent;
import com.traveltogether.trip.repository.TripMemberRepository;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.impl.TripMemberServiceImpl;

class TripMemberServiceTest {

	private final TripMemberRepository tripMemberRepository = mock(TripMemberRepository.class);
	private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
	private final TripMemberService tripMemberService = new TripMemberServiceImpl(
		tripMemberRepository, mock(MemberService.class), mock(TripRepository.class), eventPublisher);

	/** 나가면 그 회원의 종료 이벤트를 낸다 */
	@Test
	void deleteTripMemberTest() {
		givenMember(7L, TripRole.GUEST);

		tripMemberService.deleteTripMember(7L, 3L);

		verify(eventPublisher).publishEvent(new TripMemberLeftEvent(3L, 7L));
	}

	/** 강퇴하면 방장이 아니라 강퇴된 회원의 종료 이벤트를 낸다 */
	@Test
	void deleteTripMemberByHostTest() {
		givenMember(1L, TripRole.HOST);
		givenMember(7L, TripRole.GUEST);

		tripMemberService.deleteTripMemberByHost(1L, 7L, 3L);

		verify(eventPublisher).publishEvent(new TripMemberLeftEvent(3L, 7L));
	}

	/** 채팅 알림은 처음에 켜져 있고, 끄고 다시 켤 수 있다 */
	@Test
	void updateChatNotificationTest() {
		TripMember tripMember = TripMember.createGuest(null, null);
		when(tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(3L, 7L)).thenReturn(Optional.of(tripMember));
		assertThat(tripMember.isChatNotificationEnabled()).isTrue();

		tripMemberService.updateChatNotification(7L, 3L, new UpdateChatNotificationRequestDto(false));
		assertThat(tripMember.isChatNotificationEnabled()).isFalse();

		tripMemberService.updateChatNotification(7L, 3L, new UpdateChatNotificationRequestDto(true));
		assertThat(tripMember.isChatNotificationEnabled()).isTrue();
	}

	private void givenMember(Long memberId, TripRole role) {
		TripMember tripMember = mock(TripMember.class);
		when(tripMember.getRole()).thenReturn(role);
		when(tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(3L, memberId))
			.thenReturn(Optional.of(tripMember));
	}
}
