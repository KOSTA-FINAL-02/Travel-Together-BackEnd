package com.traveltogether.trip.service.impl;

import com.traveltogether.course.service.CourseService;
import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.entity.Member;
import com.traveltogether.member.service.MemberService;
import com.traveltogether.place.entity.Region;
import com.traveltogether.place.service.RegionService;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateTripRequestDto;
import com.traveltogether.trip.dto.response.GetInviteTripResponseDto;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.dto.response.GetTripResponseDto;
import com.traveltogether.trip.dto.response.GetTripsDetailResponseDto;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.enums.TripRole;
import com.traveltogether.trip.event.TripMemberLeftEvent;
import com.traveltogether.trip.repository.TripMemberRepository;
import com.traveltogether.trip.repository.TripRepository;
import com.traveltogether.trip.service.TripService;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TripServiceImpl implements TripService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    private final SecureRandom random = new SecureRandom();

    private final TripRepository tripRepository;
    private final MemberService memberService;
    private final RegionService regionService;
    private final TripMemberRepository tripMemberRepository;
    private final CourseService courseService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 여행 생성
     *
     * @param request
     * @param memberId
     */
    @Override
    @Transactional
    public Long createTrip(CreateTripRequestDto request, Long memberId) {
        // 탈퇴와 겹치면 안 되므로 회원 행을 먼저 잠근다
        if (!memberService.lockMember(memberId)) {
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }
        Member member = memberService.getMember(memberId);

        // 지역 확인
//        Region region = regionService.getRegion(request.regionId());

        // 초대 코드 생성
        String invitationCode = createInvitationCode();

        // 저장
        Trip trip = tripRepository.save(request.toEntity(invitationCode));

        // 여행 멤버 - 방장 지정
        TripMember tripMember = TripMember.createHost(trip, member);
        tripMemberRepository.save(tripMember);

        // 일차별 코스 생성
        courseService.createCourses(trip);


        return trip.getId();
    }

    /**
     * 내 여행 목록 조회(퇴장 제외)
     *
     * @param memberId
     */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<GetTripsDetailResponseDto> getMyTrips(Long memberId) {

        // 내가 속한 여행 조회
        List<Trip> trips =tripRepository.findMyTrips(memberId);

        // 멤버 여행별로 묶기
        Map<Long, List<TripMember>> membersByTripId = tripMemberRepository.findByTripInAndLeftAtIsNull(trips).stream().collect(
            Collectors.groupingBy(tripMember -> tripMember.getTrip().getId()));

        return trips.stream().map(trip -> GetTripsDetailResponseDto.from(trip, membersByTripId.getOrDefault(trip.getId(), List.of()))).toList();
    }


    /**
     * 여행 단건 조회
     *
     * @param memberId
     * @param tripId
     */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public GetTripDetailResponseDto getTripDetail(Long memberId, Long tripId) {

        // 여행 유효성
        Trip trip = findTrip(tripId);

        // 현재 구성원 조회
        List<TripMember> members = tripMemberRepository.findByTripIdAndLeftAtIsNull(tripId);

        // 요청자가 여행 멤버인지 확인 (아니면 FORBIDDEN)
        TripMember requester = members.stream()
            .filter(member -> member.getMember().getId().equals(memberId))
            .findFirst()
            .orElseThrow(() -> new CustomException(ErrorCode.FORBIDDEN));

        // 초대 코드는 방장에게만 공개
        boolean isHost = requester.getRole() == TripRole.HOST;

        return GetTripDetailResponseDto.from(trip, members, isHost);
    }

    /**
     * 초대 코드로 여행 미리보기
     *
     * @param invitationCode
     */
    @Override
    @Transactional(readOnly = true)
    public GetInviteTripResponseDto getInviteTrip(String invitationCode) {
        Trip trip = tripRepository.findTripByInvitationCode(invitationCode).orElseThrow(() -> new CustomException(
            ErrorCode.INVALID_INVITATION_CODE));
        return GetInviteTripResponseDto.from(trip);
    }

    /**
     * 여행 정보 수정 - (방장만)
     *
     * 여행명, 여행날짜
     *
     * @param memberId
     * @param tripId
     * @param requestDto
     */
    @Override
    @Transactional
    public GetTripResponseDto updateTrip(Long memberId, Long tripId,
        UpdateTripRequestDto requestDto) {

        // 여행 존재 확인
        Trip trip = findTrip(tripId);

        // 여행 멤버인지 확인
        TripMember tripMember = tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(tripId, memberId).orElseThrow(() -> new CustomException(ErrorCode.FORBIDDEN));

        // 방장인지 확인
        if(tripMember.getRole() != TripRole.HOST){
            throw new CustomException(ErrorCode.FORBIDDEN);
        }

        // 여행명 수정
        String tripName = requestDto.tripName();
        if(tripName != null){
            if(tripName.isBlank()){
                throw new CustomException(ErrorCode.INVALID_INPUT);
            }
            trip.updateTripName(tripName);
        }

        // 날짜수정
        if(requestDto.startDate() != null || requestDto.endDate() != null){
            LocalDate startDate = requestDto.startDate() != null ? requestDto.startDate() : trip.getStartDate();
            LocalDate endDate = requestDto.endDate() != null ? requestDto.endDate() : trip.getEndDate();

            if(startDate == null || endDate == null){
                throw new CustomException(ErrorCode.INVALID_INPUT);
            }

            if(ChronoUnit.DAYS.between(startDate, endDate) + 1 != trip.getDuration()){
                throw new CustomException(ErrorCode.INVALID_INPUT);
            }

            trip.updateDate(startDate, endDate);
            courseService.updateCourseDates(trip);
        }

        // 지역 수정
        if(requestDto.regionId() != null){
            Region region = regionService.getRegion(requestDto.regionId());
            trip.updateTripRegion(region);
        }

        return GetTripResponseDto.from(trip);
    }

    /**
     * 여행 삭제 - 방장만
     *
     * @param memberId
     * @param tripId
     */
    @Override
    @Transactional
    public void deleteTrip(Long memberId, Long tripId) {
        // 여행 존재 확인
        Trip trip = findTrip(tripId);

        // 여행 멤버인지 확인
        TripMember tripMember = tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(tripId, memberId).orElseThrow(() -> new CustomException(ErrorCode.FORBIDDEN));

        // 방장인지 확인
        if(tripMember.getRole() != TripRole.HOST){
            throw new CustomException(ErrorCode.FORBIDDEN);
        }

        // 삭제 전에 현재 멤버를 확보
        List<Long> memberIds = tripMemberRepository.findByTripIdAndLeftAtIsNull(tripId).stream()
            .map(member -> member.getMember().getId())
            .toList();

        // 삭제
        tripRepository.delete(trip);

        // 멤버별 AI 비서 대화 정리 (커밋 직전, 같은 트랜잭션에서 실행)
        memberIds.forEach(id -> eventPublisher.publishEvent(new TripMemberLeftEvent(tripId, id)));
    }

    /**
     * 쓰기 직전 확인용 여행 지역 id(없으면 null) 확인
     * @param tripId
     * @return
     */
    @Override
    @Transactional
    public Long getRegionIdForUpdateCheck(Long tripId) {
        return tripRepository.findRegionIdForShare(tripId);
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

    /**
     * 여행 유효성 검사
     */
    public Trip findTrip(Long tripId){
        return tripRepository.findById(tripId).orElseThrow(() -> new CustomException(ErrorCode.TRIP_NOT_FOUND));
    }

    /**
     * 여행 멤버 확인 (다른 도메인에서 사용)
     */
    @Override
    @Transactional(readOnly = true)
    public void validateTripMember(Long memberId, Long tripId) {
        if (!tripMemberRepository.existsByTripIdAndMemberIdAndLeftAtIsNull(tripId, memberId)) {
            throw new CustomException(ErrorCode.FORBIDDEN);
        }
    }
}
