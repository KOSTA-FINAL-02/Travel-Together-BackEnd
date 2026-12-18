package com.traveltogether.place.service;

import com.traveltogether.place.dto.request.CreateBookmarkRequestDto;

public interface BookmarkService {
    /**
     * 북마크 추가
     */
    Long createBookmark(Long memberId, Long tripId, CreateBookmarkRequestDto requestDto);
}
