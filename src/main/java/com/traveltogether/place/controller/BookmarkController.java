package com.traveltogether.place.controller;

import com.traveltogether.global.response.BaseResponseDto;
import com.traveltogether.global.security.CustomMemberDetails;
import com.traveltogether.place.dto.request.CreateBookmarkRequestDto;
import com.traveltogether.place.dto.response.GetBookmarksResponseDto;
import com.traveltogether.place.service.BookmarkService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trips/{trip_id}/bookmarks")
public class BookmarkController {
    private final BookmarkService bookmarkService;

    /**
     * 북마크 생성
     * @param member
     * @param tripId
     * @param requestDto
     */
    @PostMapping
    public ResponseEntity<BaseResponseDto<Long>> createBookmark(@AuthenticationPrincipal
        CustomMemberDetails member, @PathVariable("trip_id") Long tripId, @Valid @RequestBody
        CreateBookmarkRequestDto requestDto){
        Long bookmarkId = bookmarkService.createBookmark(member.memberId(), tripId, requestDto);
        return BaseResponseDto.created(bookmarkId, "북마크가 추가되었습니다.");
    }

    /**
     * 북마크 조북
     * @param member
     * @param tripId
     */
    @GetMapping
    public ResponseEntity<BaseResponseDto<List<GetBookmarksResponseDto>>> getBookmarks(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id") Long tripId){
        return BaseResponseDto.ok(bookmarkService.getBookmarks(member.memberId(), tripId));
    }

    /**
     * 북마크 삭제
     * @param member
     * @param tripId
     * @param placeId
     */
    @DeleteMapping("/{place_id}")
    public ResponseEntity<BaseResponseDto<Void>> deleteBookmark(@AuthenticationPrincipal CustomMemberDetails member, @PathVariable("trip_id")Long tripId, @PathVariable("place_id") Long placeId){
        bookmarkService.deleteBookmark(member.memberId(), tripId, placeId);
        return BaseResponseDto.ok(null);
    }

}
