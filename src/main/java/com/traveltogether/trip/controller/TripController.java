package com.traveltogether.trip.controller;


import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.JoinTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateAvailableDatesRequestDto;
import com.traveltogether.trip.dto.request.UpdateChatNotificationRequestDto;
import com.traveltogether.trip.dto.request.UpdateTripRequestDto;
import com.traveltogether.trip.dto.response.GetAvailableDatesResponseDto;
import com.traveltogether.trip.dto.response.GetInviteTripResponseDto;
import com.traveltogether.trip.dto.response.GetTripDetailResponseDto;
import com.traveltogether.trip.dto.response.GetTripMemberResponseDto;
import com.traveltogether.trip.dto.response.GetTripResponseDto;
import com.traveltogether.trip.dto.response.GetTripsDetailResponseDto;
import com.traveltogether.trip.service.AvailableDateService;
import com.traveltogether.trip.service.TripMemberService;
import com.traveltogether.trip.service.TripService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips")
public class TripController {
    private final TripService tripService;
    private final TripMemberService tripMemberService;
    private final AvailableDateService availableDateService;

    /**
     * 여행 생성
     */
    @PostMapping
    public ResponseEntity<BaseResponseDto<Long>> createTrip(@Valid @RequestBody CreateTripRequestDto request, @AuthenticationPrincipal
    CustomMemberDetails member){

        Long tripId = tripService.createTrip(request, member.memberId());
        return BaseResponseDto.created(tripId, "여행이 생성되었습니다.");
    }

    /**
     * 내 여행 조회
     */
    @GetMapping
    public ResponseEntity<BaseResponseDto<List<GetTripsDetailResponseDto>>> getMyTrips(@AuthenticationPrincipal
    CustomMemberDetails member){

        return BaseResponseDto.ok(tripService.getMyTrips(member.memberId()));
    }

    /**
     * 여행 단건 조회
     * @param member
     * @param tripId
     */
    @GetMapping("/{trip_id}")
    public ResponseEntity<BaseResponseDto<GetTripDetailResponseDto>> getTripDetail(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId){
        return(BaseResponseDto.ok(tripService.getTripDetail(member.memberId(), tripId)));
    }

    /**
     * 여행 정보 수정
     */
    @PatchMapping("/{trip_id}")
    public ResponseEntity<BaseResponseDto<GetTripResponseDto>> updateTrip(@AuthenticationPrincipal
    CustomMemberDetails member, @PathVariable("trip_id") Long tripId, @Valid @RequestBody
    UpdateTripRequestDto requestDto){

        return BaseResponseDto.ok(tripService.updateTrip(member.memberId(), tripId, requestDto));
    }

    /**
     * 초대 코드로 여행 미리보기
     */
    @GetMapping("/invitations/{invitation_code}")
    public ResponseEntity<BaseResponseDto<GetInviteTripResponseDto>> getInviteTrip(@PathVariable("invitation_code") String invitationCode){
        return BaseResponseDto.ok(tripService.getInviteTrip(invitationCode));
    }

    /**
     * 여행 참여
     */
    @PostMapping("/join")
    public ResponseEntity<BaseResponseDto<Long>> joinTrip(@AuthenticationPrincipal CustomMemberDetails member, @Valid @RequestBody
        JoinTripRequestDto requestDto){
        Long tripId = tripMemberService.createTripMember(member.memberId(), requestDto);
        return BaseResponseDto.created(tripId, "여행에 참여했습니다.");

    }

    /**
     * 여행 나가기
     */
    @DeleteMapping("/{trip_id}/members/me")
    public ResponseEntity<BaseResponseDto<Void>> deleteTripMember(@AuthenticationPrincipal
    CustomMemberDetails member, @PathVariable("trip_id") Long tripId){

        tripMemberService.deleteTripMember(member.memberId(), tripId);

        return BaseResponseDto.ok(null);
    }

    /**
     * 여행 강퇴
     */
    @DeleteMapping("/{trip_id}/members/{member_id}")
    public ResponseEntity<BaseResponseDto<Void>> deleteTripMemberByHost(@AuthenticationPrincipal
    CustomMemberDetails member, @PathVariable("trip_id") Long tripId, @PathVariable("member_id") Long memberId){
        tripMemberService.deleteTripMemberByHost(member.memberId(), memberId, tripId);
        return BaseResponseDto.ok(null);
    }

    /**
     * 여행 삭제(방장만)
     */
    @DeleteMapping("/{trip_id}")
    public ResponseEntity<BaseResponseDto<Void>> deleteTrip(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId){
        tripService.deleteTrip(member.memberId(), tripId);
        return BaseResponseDto.ok(null);
    }

    /**
     * 여행 멤버 조회
     */
    @GetMapping("/{trip_id}/members")
    public ResponseEntity<BaseResponseDto<List<GetTripMemberResponseDto>>> getTripMembers(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId){
        return BaseResponseDto.ok(tripMemberService.getTripMembers(member.memberId(), tripId));
    }

    /**
     * 이 여행방의 내 채팅 알림 켜기·끄기
     */
    @PatchMapping("/{trip_id}/chat-notification")
    public ResponseEntity<BaseResponseDto<Void>> updateChatNotification(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId, @Valid @RequestBody
        UpdateChatNotificationRequestDto requestDto){
        tripMemberService.updateChatNotification(member.memberId(), tripId, requestDto);
        return BaseResponseDto.ok(null);
    }

    /**
     * 가능한 날짜 저장(교체)
     */
    @PutMapping("/{trip_id}/available-dates")
    public ResponseEntity<BaseResponseDto<Void>> updateAvailableDate(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId, @Valid @RequestBody
        UpdateAvailableDatesRequestDto requestDto){

        availableDateService.updateAvailableDate(member.memberId(), tripId, requestDto);
        return BaseResponseDto.ok(null);
    }

    /**
     * 가능한 날짜 조회
     */
    @GetMapping("/{trip_id}/available-dates")
    public ResponseEntity<BaseResponseDto<List<GetAvailableDatesResponseDto>>> getAvailableDate(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId){


        return BaseResponseDto.ok(availableDateService.getAvailableDates(member.memberId(), tripId));
    }

}
