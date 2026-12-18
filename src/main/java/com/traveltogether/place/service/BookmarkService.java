package com.traveltogether.place.service;

import com.traveltogether.place.dto.request.CreateBookmarkRequestDto;
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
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
}
