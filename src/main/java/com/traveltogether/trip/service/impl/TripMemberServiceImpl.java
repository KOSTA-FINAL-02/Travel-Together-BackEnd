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

        Member member = memberService.getMember(memberId);

        // 초대 코드 확인
        Trip trip = tripRepository.findTripByInvitationCode(requestDto.invitationCode()).orElseThrow(() -> new CustomException(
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
                Optional<TripMember> newHost = tripMemberRepository.findByTripIdAndLeftAtIsNull(tripId).stream()
                    .filter(other -> !other.getId().equals(tripMember.getId()))
                    .min(Comparator.comparing(TripMember::getId));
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
