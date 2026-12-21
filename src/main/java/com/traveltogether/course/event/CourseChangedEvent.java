package com.traveltogether.course.event;

import java.util.List;

import com.traveltogether.course.dto.response.GetCourseResponseDto;

/**
 * 코스 일차가 바뀜(장소 추가·여러 일차 추가·삭제·옮기기, 여행 날짜 수정). 커밋된 뒤 같은 여행의 코스방으로 보낸다.
 * 처리기는 커밋 뒤에 실행되어 영속성 컨텍스트가 닫혀 있을 수 있으므로, 엔티티가 아니라 트랜잭션 안에서 만든 응답 DTO를 담는다.
 * 바뀐 일차만 담고, 일차마다 하나씩 보낸다(프론트는 version으로 반영)
 */
public record CourseChangedEvent(Long tripId, List<GetCourseResponseDto> courses) {

	/** 이벤트를 남긴 뒤 바깥에서 목록을 바꿔도 보낼 내용이 바뀌지 않게 복사한다 */
	public CourseChangedEvent {
		courses = List.copyOf(courses);
	}

	/** 일차 하나가 바뀐 경우(장소 추가·삭제·옮기기) */
	public static CourseChangedEvent of(Long tripId, GetCourseResponseDto course) {
		return new CourseChangedEvent(tripId, List.of(course));
	}

	/** 여러 일차가 바뀐 경우(여러 일차 장소 추가, 여행 날짜 수정) */
	public static CourseChangedEvent of(Long tripId, List<GetCourseResponseDto> courses) {
		return new CourseChangedEvent(tripId, courses);
	}
}
