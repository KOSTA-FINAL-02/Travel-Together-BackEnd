package com.traveltogether.trip.controller;


import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.member.controller.MemberController;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.dto.request.UpdateTripRequestDto;
import com.traveltogether.trip.dto.response.GetTripResponseDto;
import com.traveltogether.trip.dto.response.GetTripsResponseDto;
import com.traveltogether.trip.service.TripService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.java.Log;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips")
public class TripController {
    private final TripService tripService;

    /**
     * 여행 생성
     */
    @PostMapping
    public ResponseEntity<BaseResponseDto<Long>> createTrip(@Valid @RequestBody CreateTripRequestDto request, @SessionAttribute(name = MemberController.LOGIN_MEMBER_ID, required = false) Long memberId){
        // 로그인 여부
        if(memberId==null){
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }

        Long tripId = tripService.createTrip(request, memberId);
        return BaseResponseDto.created(tripId, "여행이 생성되었습니다.");
    }

    /**
     * 내 여행 조회
     */
    @GetMapping
    public ResponseEntity<BaseResponseDto<List<GetTripsResponseDto>>> getMyTrips(@SessionAttribute(name = MemberController.LOGIN_MEMBER_ID, required = false) Long memberId){
        // 로그인 여부
        if(memberId==null){
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }

        return BaseResponseDto.ok(tripService.getMyTrips(memberId));
    }

    /**
     * 여행 정보 수정
     */
    @PatchMapping("/{tripId}")
    public ResponseEntity<BaseResponseDto<GetTripResponseDto>> updateTrip(@SessionAttribute(name = MemberController.LOGIN_MEMBER_ID, required = false) Long memberId, @PathVariable Long tripId, @Valid @RequestBody
        UpdateTripRequestDto requestDto){
        // 로그인 여부
        if(memberId==null){
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }

        return BaseResponseDto.ok(tripService.updateTrip(memberId, tripId, requestDto));
    }

}
