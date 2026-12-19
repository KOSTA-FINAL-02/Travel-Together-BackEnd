package com.traveltogether.place.service;

import com.traveltogether.place.dto.request.CreateBookmarkRequestDto;
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
import java.util.Collection;
import java.util.List;

public interface BookmarkService {
    /**
     * 북마크 추가
     */
    Long createBookmark(Long memberId, Long tripId, CreateBookmarkRequestDto requestDto);

    /**
     * 전체 북마크 조회
     */
    List<GetBookmarksResponseDto> getBookmarks(Long memberId, Long tripId);

    /**
     * 북마크 삭제
     */
    void deleteBookmark(Long memberId, Long tripId, Long placeId);

    /**
     * 아직 북마크되지 않은 장소만 북마크 - course 도메인의 코스 장소 추가에서 호출
     * 이미 있는 장소는 건너뛰고 예외를 던지지 않는다. 멤버 확인·장소 확인은 호출하는 쪽이 끝낸 뒤 부른다
     */
    void createBookmarksIfAbsent(Long tripId, Collection<Long> placeIds);
}
