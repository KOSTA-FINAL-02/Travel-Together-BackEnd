package com.traveltogether.place.event;

/** 여행의 북마크가 추가·삭제됨. 커밋된 뒤 같은 여행의 북마크방으로 알린다 */
public record BookmarkChangedEvent(Long tripId) {
}
