package com.traveltogether.trip.service;

import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.place.entity.Region;
import com.traveltogether.place.service.RegionService;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.repository.TripMemberRepository;
import com.traveltogether.trip.repository.TripRepository;
import java.security.SecureRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TripServiceImpl implements TripService{
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private final SecureRandom random = new SecureRandom();

    private final TripRepository tripRepository;
    private final MemberService memberService;
    private final RegionService regionService;
    private final TripMemberRepository tripMemberRepository;

    /**
     * 여행 생성
     *
     * @param request
     * @param memberId
     */
    @Override
    @Transactional
    public Long createTrip(CreateTripRequestDto request, Long memberId) {
        // 회원 유효성 확인
        Member member = memberService.getMember(memberId);

        // 지역 확인
        Region region = regionService.getRegion(request.regionId());

        // 초대 코드 생성
        String invitationCode = createInvitationCode();

        // 저장
        Trip trip = tripRepository.save(request.toEntity(region, invitationCode));

        // 여행 멤버 - 방장 지정
        TripMember tripMember = TripMember.createHost(trip, member);
        tripMemberRepository.save(tripMember);

        return trip.getId();
    }



    /**
     * 초대 코드 생성
     * @return
     */
    private String createInvitationCode() {
        String code;
        do {
            StringBuilder builder = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                builder.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            code = builder.toString();
        } while (tripRepository.existsByInvitationCode(code));
        return code;
    }
}
