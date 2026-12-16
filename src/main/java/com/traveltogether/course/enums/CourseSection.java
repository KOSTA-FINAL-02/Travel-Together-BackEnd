package com.traveltogether.course.enums;

/**
 * 하루 일정의 구간. 선언 순서가 화면에 보이는 순서다.
 * DB에는 문자열로 저장하므로 정렬은 ordinal() 기준으로 Service에서 한다.
 */
public enum CourseSection {
	MORNING,
	LUNCH,
	DINNER
}
