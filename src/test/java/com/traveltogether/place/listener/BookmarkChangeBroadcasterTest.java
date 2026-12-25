package com.traveltogether.place.listener;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.traveltogether.place.dto.response.BookmarkChangedResponseDto;
import com.traveltogether.place.event.BookmarkChangedEvent;

class BookmarkChangeBroadcasterTest {

	private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);

	/** 그 여행의 북마크방으로 여행 id를 보낸다 */
	@Test
	void broadcastTest() {
		new BookmarkChangeBroadcaster(messagingTemplate).broadcast(new BookmarkChangedEvent(5L));

		verify(messagingTemplate).convertAndSend("/topic/trips/5/bookmarks", new BookmarkChangedResponseDto(5L));
	}
}
