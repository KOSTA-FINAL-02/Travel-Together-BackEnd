package com.traveltogether.course.listener;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.event.CourseChangedEvent;

/** 코스 변경 처리기 테스트. 메시지 템플릿은 mock으로 대체한다 */
class CourseChangeBroadcasterTest {

	private static final String DESTINATION = "/topic/trips/5/courses";

	private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
	private final CourseChangeBroadcaster broadcaster = new CourseChangeBroadcaster(messagingTemplate);

	private final GetCourseResponseDto day1 = new GetCourseResponseDto(10L, 1, LocalDate.of(2026, 12, 21), 3L, List.of());
	private final GetCourseResponseDto day2 = new GetCourseResponseDto(11L, 2, LocalDate.of(2026, 12, 22), 1L, List.of());

	/** 바뀐 일차마다 그 여행의 코스방으로 메시지 하나씩 보낸다 */
	@Test
	void broadcastTest() {
		broadcaster.broadcast(CourseChangedEvent.of(5L, List.of(day1, day2)));

		verify(messagingTemplate).convertAndSend(DESTINATION, day1);
		verify(messagingTemplate).convertAndSend(DESTINATION, day2);
	}

	/** 커밋 뒤라 한 일차 보내기에 실패해도 예외를 밖으로 던지지 않고 다음 일차를 계속 보낸다 */
	@Test
	void broadcastFailureTest() {
		doThrow(new MessageDeliveryException("broker unavailable"))
			.when(messagingTemplate).convertAndSend(eq(DESTINATION), eq(day1));

		assertThatCode(() -> broadcaster.broadcast(CourseChangedEvent.of(5L, List.of(day1, day2))))
			.doesNotThrowAnyException();
		verify(messagingTemplate).convertAndSend(DESTINATION, day2);
	}
}
