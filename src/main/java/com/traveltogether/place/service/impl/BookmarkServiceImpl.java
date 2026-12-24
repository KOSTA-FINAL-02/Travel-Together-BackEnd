package com.traveltogether.place.service.impl;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.place.dto.request.CreateBookmarkRequestDto;
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
import com.traveltogether.place.entity.Bookmark;
import com.traveltogether.place.entity.Place;
import com.traveltogether.place.event.BookmarkChangedEvent;
import com.traveltogether.place.repository.BookmarkRepository;
import com.traveltogether.place.service.BookmarkService;
import com.traveltogether.place.service.PlaceService;
import com.traveltogether.trip.entity.Trip;
import com.traveltogether.trip.entity.TripMember;
import com.traveltogether.trip.service.TripMemberService;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookmarkServiceImpl implements BookmarkService {
    private final BookmarkRepository bookmarkRepository;
    private final TripMemberService tripMemberService;
    private final PlaceService placeService;
    private final ApplicationEventPublisher eventPublisher;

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
            eventPublisher.publishEvent(new BookmarkChangedEvent(tripId));
            return bookmark.getId();
        } catch (DataIntegrityViolationException e) {
            throw new CustomException(ErrorCode.ALREADY_BOOKMARKED_PLACE);
        }

    }

    /**
     * 전체 북마크 조회
     *
     * @param memberId
     * @param tripId
     */
    @Override
    @Transactional(readOnly = true)
    public List<GetBookmarksResponseDto> getBookmarks(Long memberId, Long tripId) {
        // 여행 멤버인지 확인
        tripMemberService.getActiveTripMember(tripId, memberId);

        // 북마크 조회
        List<Bookmark> bookmarks = bookmarkRepository.findByTripIdOrderByIdDesc(tripId);


        return bookmarks.stream().map(bookmark -> GetBookmarksResponseDto.from(bookmark, bookmark.getPlace())).toList();
    }

    /**
     * 북마크 삭제
     *
     * @param memberId
     * @param tripId
     * @param placeId
     */
    @Override
    @Transactional
    public void deleteBookmark(Long memberId, Long tripId, Long placeId) {
        // 여행 멤버인지 확인
        tripMemberService.getActiveTripMember(tripId, memberId);

        Bookmark bookmark = bookmarkRepository.findByTripIdAndPlaceId(tripId, placeId)
            .orElseThrow(() -> new CustomException(ErrorCode.BOOKMARK_NOT_FOUND));
        bookmarkRepository.delete(bookmark);
        eventPublisher.publishEvent(new BookmarkChangedEvent(tripId));
    }

    /**
     * 아직 북마크되지 않은 장소만 북마크 - course 도메인의 코스 장소 추가에서 호출
     * 이미 있는 장소는 건너뛰고 예외를 던지지 않는다. 멤버 확인·장소 확인은 호출하는 쪽이 끝낸 뒤 부른다
     *
     * @param tripId
     * @param placeIds
     */
    @Override
    @Transactional
    public void createBookmarksIfAbsent(Long tripId, Collection<Long> placeIds) {
        int createdCount = 0;
        for (Long placeId : new LinkedHashSet<>(placeIds)) {
            createdCount += bookmarkRepository.insertIfAbsent(tripId, placeId);
        }
        // 모두 이미 있던 장소면 바뀐 것이 없어 알리지 않는다
        if (createdCount > 0) {
            eventPublisher.publishEvent(new BookmarkChangedEvent(tripId));
        }
    }
}
