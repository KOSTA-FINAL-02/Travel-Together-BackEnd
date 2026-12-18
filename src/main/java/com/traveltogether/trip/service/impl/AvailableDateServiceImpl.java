package com.traveltogether.trip.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.trip.dto.request.UpdateAvailableDatesRequestDto;
import com.traveltogether.trip.dto.response.GetAvailableDatesResponseDto;
import com.traveltogether.trip.entity.AvailableDate;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.repository.AvailableDateRepository;
import com.traveltogether.trip.repository.TripMemberRepository;
import com.traveltogether.trip.service.AvailableDateService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AvailableDateServiceImpl implements AvailableDateService {
    private final TripMemberRepository tripMemberRepository;
    private final AvailableDateRepository availableDateRepository;

    /**
     * 가능한 날짜 추가
     *
     * @param requestDto
     */
    @Override
    @Transactional
    public void UpdateAvailableDate(Long memberId, Long tripId, UpdateAvailableDatesRequestDto requestDto) {
        // 여행 멤버 유효성체크
        TripMember tripMember = tripMemberRepository.findByTripIdAndMemberIdAndLeftAtIsNull(tripId, memberId).orElseThrow(() -> new CustomException(
            ErrorCode.FORBIDDEN));

        // 날짜 전체 삭제
        availableDateRepository.deleteByTripMember(tripMember);
        availableDateRepository.flush(); // 삭제를 DB에 먼저 반영

        // 새 날짜 저장
        List<AvailableDate> availableDates =
            requestDto.dates().stream().distinct().map(date -> AvailableDate.builder().tripMember(tripMember).date(date).build()).toList();


        availableDateRepository.saveAll(availableDates);
    }

    /**
     * 멤버 전체의 가능한 날짜 조회
     *
     * @param tripId
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetAvailableDatesResponseDto> GetAvailableDates(Long tripId) {
        return List.of();
    }
}
