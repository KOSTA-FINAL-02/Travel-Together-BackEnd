package com.traveltogether.trip.controller;


import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.trip.dto.request.CreateTripRequestDto;
import com.traveltogether.trip.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips")
public class TripController {
    private final TripService tripService;

    /**
     * 여행 생성
     */
    @PostMapping
    public ResponseEntity<BaseResponseDto<Long>> createTrip(@Valid @RequestBody CreateTripRequestDto request, @AuthenticationPrincipal CustomMemberDetails member){
        Long tripId = tripService.createTrip(request, member.memberId());
        return BaseResponseDto.created(tripId, "여행이 생성되었습니다.");
    }

}
