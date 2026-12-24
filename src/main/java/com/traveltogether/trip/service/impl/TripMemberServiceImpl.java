package com.traveltogether.trip.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateChatNotificationRequestDto;
import com.traveltogether.trip.dto.response.GetTripMemberResponseDto;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.enums.TripRole;
import com.traveltogether.trip.event.TripMemberJoinedEvent;
import com.traveltogether.trip.event.TripMemberLeftEvent;
import com.traveltogether.trip.repository.TripMemberRepository;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripMemberService;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TripMemberServiceImpl implements TripMemberService {
    private final TripMemberRepository tripMemberRepository;
    private final MemberService memberService;
    private final TripRepository tripRepository;
    private final ApplicationEventPublisher eventPublisher;


    /**
     * 여행 참여
     *
     * @param memberId
     */
    @Override
    @Transactional
    public Long createTripMember(Long memberId, JoinTripRequestDto requestDto) {
        // 탈퇴와 겹치면 안 되므로 회원 행을 먼저 잠근다
        if (!memberService.lockMember(memberId)) {
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }

        Member member = memberService.getMember(memberId);

        // 초대 코드 확인
        Trip trip = tripRepository.findByInvitationCodeForUpdate(requestDto.invitationCode()).orElseThrow(() -> new CustomException(
            ErrorCode.INVALID_INVITATION_CODE));

        // 이미 참여중인지 확인
        if(tripMemberRepository.existsByTripIdAndMemberIdAndLeftAtIsNull(trip.getId(), memberId)){
            throw new CustomException(ErrorCode.ALREADY_JOINED);
        }

        // 나간 이력이 있으면 재참여 불가
        if (tripMemberRepository.existsByTripIdAndMemberIdAndLeftAtIsNotNull(trip.getId(), memberId)) {
            throw new CustomException(ErrorCode.CANNOT_REJOIN);
        }


        // 저장
        TripMember tripMember = TripMember.createGuest(trip, member);
        tripMemberRepository.save(tripMember);
        eventPublisher.publishEvent(new TripMemberJoinedEvent(trip.getId(), memberId));


        return trip.getId();
    }

    /**
     * 여행 나가기
     *
     * @param memberId
     * @param tripId
     */
    @Override
    @Transactional
    public void deleteTripMember(Long memberId, Long tripId) {
        // 방장을 넘겨받는 중이면 끝난 뒤의 역할을 읽도록 먼저 잠근다
        memberService.lockMember(memberId);

        // 여행 멤버 여부 확인
        TripMember tripMember = tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(tripId, memberId).orElseThrow(() -> new CustomException(ErrorCode.TRIP_MEMBER_NOT_FOUND));

        // 호스트가 아닌지 확인(호스트는 나갈 수 없다)
        if(tripMember.getRole() == TripRole.HOST){
            throw new CustomException(ErrorCode.HOST_CANNOT_LEAVE);
        }

        // 여행 나가기
        tripMember.leave();
        eventPublisher.publishEvent(new TripMemberLeftEvent(tripId, memberId));

    }

    /**
     * 참여 중인 모든 여행에서 나가기 (회원 탈퇴)
     *
     * @param memberId
     */
    @Override
    @Transactional
    public void deleteAllTripMembers(Long memberId) {
        for (TripMember tripMember : tripMemberRepository.findByMemberIdAndLeftAtIsNull(memberId)) {
            Trip trip = tripMember.getTrip();
            Long tripId = trip.getId();

            if (tripMember.getRole() == TripRole.HOST) {
                // 남은 멤버가 없다고 확인한 뒤 지우기까지, 다른 회원이 참여하지 못하게 한다
                tripRepository.lockById(tripId);

                // 넘겨받을 사람이 동시에 나가거나 탈퇴할 수 있어, 잠근 뒤 아직 참여 중인지 다시 확인한다
                Optional<TripMember> newHost = tripMemberRepository.findByTripIdAndLeftAtIsNull(tripId).stream()
                    .filter(other -> !other.getId().equals(tripMember.getId()))
                    .sorted(Comparator.comparing(TripMember::getId))
                    .filter(other -> {
                        Long otherId = other.getMember().getId();
                        return memberService.lockMember(otherId)
                            && tripMemberRepository.existsByTripIdAndMemberIdAndLeftAtIsNull(tripId, otherId);
                    })
                    .findFirst();
                if (newHost.isEmpty()) {
                    tripRepository.delete(trip);
                    eventPublisher.publishEvent(new TripMemberLeftEvent(tripId, memberId));
                    continue;
                }
                tripMember.handOverHost(newHost.get());
            }

            tripMember.leave();
            eventPublisher.publishEvent(new TripMemberLeftEvent(tripId, memberId));
        }
    }

    /**
     * 여행 강퇴
     *
     * @param memberId
     * @param tripMemberId
     * @param tripId
     */
    @Override
    @Transactional
    public void deleteTripMemberByHost(Long memberId, Long tripMemberId, Long tripId) {
        // 방장 여행 멤버 여부 확인
        TripMember tripMember = tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(tripId, memberId).orElseThrow(() -> new CustomException(ErrorCode.TRIP_MEMBER_NOT_FOUND));

        // 호스트인지 확인
        if(tripMember.getRole() != TripRole.HOST){
            throw new CustomException(ErrorCode.GUEST_CANNOT_KICK);
        }

        // 강퇴할 멤버가 방장을 넘겨받는 중이면 끝난 뒤의 역할을 읽는다 (tripMemberId는 회원 id다)
        memberService.lockMember(tripMemberId);

        // 강퇴 멤버 여행 멤버 여부 확인
        TripMember kickTripMember = tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(tripId, tripMemberId).orElseThrow(() -> new CustomException(ErrorCode.TRIP_MEMBER_NOT_FOUND));

        // 호스트가 아닌지 확인(호스트는 나갈 수 없다)
        if(kickTripMember.getRole() == TripRole.HOST){
            throw new CustomException(ErrorCode.HOST_CANNOT_LEAVE);
        }

        // 여행 나가기
        kickTripMember.leave();
        eventPublisher.publishEvent(new TripMemberLeftEvent(tripId, tripMemberId));

    }

    /**
     * 여행 멤버 목록 조회
     *
     * @param memberId
     * @param tripId
     */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<GetTripMemberResponseDto> getTripMembers(Long memberId, Long tripId) {
        // 여행 멤버인지 확인
        getActiveTripMember(tripId, memberId);

        // 현재 구성원 조회
        List<TripMember> members = tripMemberRepository.findByTripIdAndLeftAtIsNull(tripId);

        return members.stream().map(GetTripMemberResponseDto::from).toList();
    }

    /**
     * 여행의 현재 멤버 여부조회
     *
     * @param tripId
     * @param memberId
     */
    @Override
    @Transactional(readOnly = true)
    public TripMember getActiveTripMember(Long tripId, Long memberId) {
        return tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(tripId, memberId)
            .orElseThrow(() -> new CustomException(ErrorCode.FORBIDDEN));
    }

    /**
     * 여행의 현재 멤버 목록조회
     *
     * @param tripId
     */
    @Override
    @Transactional(readOnly = true)
    public List<TripMember> getActiveTripMembers(Long tripId) {
        return tripMemberRepository.findByTripIdAndLeftAtIsNull(tripId);
    }

    /**
     * 이 여행방의 내 채팅 알림 켜기·끄기
     *
     * @param memberId
     * @param tripId
     * @param requestDto
     */
    @Override
    @Transactional
    public void updateChatNotification(Long memberId, Long tripId, UpdateChatNotificationRequestDto requestDto) {
        getActiveTripMember(tripId, memberId).updateChatNotification(requestDto.enabled());
    }
}
