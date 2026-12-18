package com.traveltogether.trip.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.repository.TripMemberRepository;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TripMemberServiceImpl implements TripMemberService {
    private final TripMemberRepository tripMemberRepository;
    private final MemberService memberService;
    private final TripRepository tripRepository;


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


        // 저장
        TripMember tripMember = TripMember.createGuest(trip, member);
        tripMemberRepository.save(tripMember);


        return trip.getId();
    }

    /**
     * 여행의 현재 멤버 조회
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
}
