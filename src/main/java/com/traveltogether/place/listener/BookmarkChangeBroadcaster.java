package com.traveltogether.place.listener;

import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.place.dto.response.BookmarkChangedResponseDto;
import com.traveltogether.place.event.BookmarkChangedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 북마크 변경을 같은 여행의 북마크방(/topic/trips/{trip_id}/bookmarks)으로 알린다 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookmarkChangeBroadcaster {

	private final SimpMessagingTemplate messagingTemplate;

	/** 커밋된 뒤에 보낸다. 롤백되면 불리지 않는다. 보내기에 실패해도 요청은 성공이므로 로그만 남긴다 */
	@TransactionalEventListener
	public void broadcast(BookmarkChangedEvent event) {
		String destination = "/topic/trips/" + event.tripId() + "/bookmarks";
		try {
			messagingTemplate.convertAndSend(destination, BookmarkChangedResponseDto.of(event.tripId()));
		} catch (MessagingException e) {
			log.warn("[WS] BOOKMARK BROADCAST FAILED dest={}", destination, e);
		}
	}
}
