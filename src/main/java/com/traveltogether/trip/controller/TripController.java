package com.traveltogether.trip.controller;

import com.traveltogether.global.dto.BaseResponseDto;
import com.traveltogether.trip.dto.request.CreateTripRequest;
import com.traveltogether.trip.dto.response.CreateTripResponse;
import com.traveltogether.trip.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips")
@RequiredArgsConstructor
@Slf4j
public class TripController {
    private final TripService tripService;


    /**
     * 여행 생성
     * @param req
     * @return
     */
    @PostMapping
    public ResponseEntity<BaseResponseDto<CreateTripResponse>> createTrip(@Valid @RequestBody CreateTripRequest req /*, @AuthenticationPrincipal*/){
        log.info("trip = {}", req);

        CreateTripResponse response = tripService.createTrip(req);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(BaseResponseDto.created("여행을 만들었습니다.", response));

    }

}
