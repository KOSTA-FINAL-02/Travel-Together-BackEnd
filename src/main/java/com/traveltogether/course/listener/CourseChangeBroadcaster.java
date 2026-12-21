package com.traveltogether.course.listener;

import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.traveltogether.course.dto.response.GetCourseResponseDto;
import com.traveltogether.course.event.CourseChangedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 코스 변경 이벤트를 받아 같은 여행의 코스방(/topic/trips/{trip_id}/courses)으로 보낸다.
 * 장소 추가·삭제·옮기기는 REST로 보내고, 다른 멤버는 커밋된 변경을 여기서 받는다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CourseChangeBroadcaster {

	private static final String TRIP_TOPIC_PREFIX = "/topic/trips/";
	private static final String COURSE_TOPIC_SUFFIX = "/courses";

	private final SimpMessagingTemplate messagingTemplate;

	/**
	 * 커밋된 코스 변경을 그 여행의 코스방으로 보낸다. 롤백되면 불리지 않는다.
	 * 일차마다 메시지 하나(GetCourseResponseDto, HTTP 응답과 같은 모양)를 보낸다.
	 * 트랜잭션 밖에서 남긴 이벤트는 되돌릴 것이 없으므로 바로 보낸다(fallbackExecution). 기본값이면 조용히 건너뛴다.
	 * 이미 커밋된 뒤라 보내기에 실패해도 요청은 성공으로 끝나야 하므로 예외는 로그만 남긴다.
	 * 놓친 알림은 앱이 version 건너뜀·다시 연결 때 다시 조회해 따라잡는다
	 */
	@TransactionalEventListener(fallbackExecution = true)
	public void broadcast(CourseChangedEvent event) {
		String destination = TRIP_TOPIC_PREFIX + event.tripId() + COURSE_TOPIC_SUFFIX;
		for (GetCourseResponseDto course : event.courses()) {
			try {
				messagingTemplate.convertAndSend(destination, course);
				log.debug("[WS] COURSE BROADCAST dest={} course={} version={}", destination, course.courseId(),
					course.version());
			} catch (MessagingException e) {
				log.warn("[WS] COURSE BROADCAST FAILED dest={} course={} version={}", destination, course.courseId(),
					course.version(), e);
			}
		}
	}
}
