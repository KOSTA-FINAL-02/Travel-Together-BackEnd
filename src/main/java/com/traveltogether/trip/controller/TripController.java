package com.traveltogether.trip.controller;

import com.traveltogether.trip.dto.request.CreateTripRequest;
import com.traveltogether.trip.dto.request.UpdateTripRequest;
import com.traveltogether.trip.dto.response.CreateTripResponse;
import com.traveltogether.trip.dto.response.GetTripResponse;
import com.traveltogether.trip.dto.response.UpdateTripResponse;
import com.traveltogether.trip.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
    public ResponseEntity<CreateTripResponse> createTrip(@Valid @RequestBody CreateTripRequest req /*, @AuthenticationPrincipal*/){
        log.info("trip = {}", req);

        CreateTripResponse response = tripService.createTrip(req);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(response);

    }

    /**
     * 여행 수정
     */
    @PatchMapping("/{tripId}")
    public ResponseEntity<UpdateTripResponse> updateTrip(@PathVariable Long tripId, @Valid @RequestBody UpdateTripRequest req){
        log.info("updateTrip = {}", req);

        UpdateTripResponse response = tripService.updateTrip(tripId, req);
        return ResponseEntity.ok(response);
    }

    /**
     * 여행 상세 조회
     */
    @GetMapping("/{trip_id}")
    public ResponseEntity<GetTripResponse> getTrip(@PathVariable("trip_id") Long tripId) {
        return ResponseEntity.ok(tripService.getTrip(tripId));
    }
}
