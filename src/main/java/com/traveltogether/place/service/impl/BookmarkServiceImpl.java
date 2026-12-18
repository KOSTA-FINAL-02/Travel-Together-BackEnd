package com.traveltogether.place.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.dto.request.CreateBookmarkRequestDto;
import com.traveltogether.place.entity.Bookmark;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.repository.BookmarkRepository;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookmarkServiceImpl implements BookmarkService {
    private final BookmarkRepository bookmarkRepository;
    private final TripMemberService tripMemberService;
    private final PlaceService placeService;

    /**
     * 북마크 추가
     *
     * @param memberId
     * @param tripId
     * @param requestDto
     */
    @Override
    @Transactional
    public Long createBookmark(Long memberId, Long tripId, CreateBookmarkRequestDto requestDto) {

        // 여행 멤버인지 확인
        TripMember tripMember = tripMemberService.getActiveTripMember(tripId, memberId);
        Trip trip = tripMember.getTrip();

        // 장소 유효성 확인
        Place place = placeService.getPlace(requestDto.placeId());

        // 북마크 중복 여부 확인
        if(bookmarkRepository.existsByTripIdAndPlaceId(tripId, requestDto.placeId())){
            throw new CustomException(ErrorCode.ALREADY_BOOKMARKED_PLACE);
        }

        // 북마크 저장
        // 동시 요청으로 UNIQUE 제약에 걸리면 중복 북마크 처리
        try {
            Bookmark bookmark = bookmarkRepository.save(Bookmark.create(trip, place));
            return bookmark.getId();
        } catch (DataIntegrityViolationException e) {
            throw new CustomException(ErrorCode.ALREADY_BOOKMARKED_PLACE);
        }

    }
}
