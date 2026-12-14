package com.traveltogether.trip.service;

import com.traveltogether.place.entity.Region;
import com.traveltogether.place.service.RegionService;
import com.traveltogether.trip.dto.request.CreateTripRequest;
import com.traveltogether.trip.dto.request.SaveAvailableDateRequest;
import com.traveltogether.trip.dto.request.UpdateTripRequest;
import com.traveltogether.trip.dto.response.CreateTripResponse;
import com.traveltogether.trip.dto.response.GetTripResponse;
import com.traveltogether.trip.dto.response.SaveAvailableDateResponse;
import com.traveltogether.trip.dto.response.UpdateTripResponse;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.repository.TripRepository;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class TripServiceImpl implements TripService {
    private final TripRepository tripRepository;
    private final RegionService regionService;



    /**
     * 여행 생성
     *
     * @param request
     */
    @Override
    @Transactional
    public CreateTripResponse createTrip(CreateTripRequest request) {
        // TODO 회원 유효성 확인

        // 지역 유효성 확인
        Region region = regionService.findRegion(request.regionId());

        // TODO 초대 코드 생성
        String invitationCode = UUID.randomUUID().toString().substring(0, 8);

        // 여행 저장
        Trip trip = tripRepository.save(request.toEntity(region, invitationCode));

        // TODO 생성한 회원을 여행 방장으로 저장


        return CreateTripResponse.from(trip);
    }

    /**
     * 여행 상세 조회
     * @param tripId
     * @return
     */
    @Override
    @Transactional(readOnly = true)
    public GetTripResponse getTrip(Long tripId) {
        // TODO 여행 멤버 유효성 검사

        Trip trip = tripRepository.findById(tripId).orElseThrow(() -> new ResponseStatusException(
            HttpStatus.NOT_FOUND, "존재하지 않는 여행입니다."));

        return GetTripResponse.from(trip);
    }


    /**
     * 여행 정보 수정
     *
     * @param request
     */
    @Override
    @Transactional
    public UpdateTripResponse updateTrip(Long tripId, UpdateTripRequest request) {
        // TODO 회원 유효성 검사
        Trip trip = tripRepository.findById(tripId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "존재하지 않는 여행입니다."));

        LocalDate start = request.startDate();
        LocalDate end = request.endDate();

        // 날짜는 둘 다 있거나 둘다 null이어야 한다.
        if ((start == null) != (end == null) || (start != null && end.isBefore(start))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "날짜를 확인해 주세요.");
        }

        if (request.tripName() != null && request.tripName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "여행 이름을 입력해 주세요.");
        }

        trip.update(request.tripName(), start, end);

        return UpdateTripResponse.from(trip);
    }

    /**
     * 가능 날짜 등록 / 수정
     *
     * @param request
     */
    @Override
    public SaveAvailableDateResponse SaveMyAvailableDates(SaveAvailableDateRequest request) {

        // TODO 여행 멤버 유효성 검사


        return null;
    }
}
