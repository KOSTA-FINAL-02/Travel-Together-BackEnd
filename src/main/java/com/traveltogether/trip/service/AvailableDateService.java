package com.traveltogether.trip.service;

import com.traveltogether.trip.dto.request.UpdateAvailableDatesRequestDto;
import com.traveltogether.trip.dto.response.GetAvailableDatesResponseDto;
import java.util.List;

public interface AvailableDateService {

    /**
     * 가능한 날짜 추가
     */
    void updateAvailableDate(Long memberId, Long tripId, UpdateAvailableDatesRequestDto requestDto);

    /**
     * 멤버 전체의 가능한 날짜 조회
     */
    List<GetAvailableDatesResponseDto> getAvailableDates(Long memberId, Long tripId);

}
