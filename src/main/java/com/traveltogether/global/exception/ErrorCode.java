package com.traveltogether.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	// 400 Bad Request
	INVALID_INPUT(40000, HttpStatus.BAD_REQUEST, "잘못된 입력값입니다."),
	INVALID_INVITATION_CODE(40001, HttpStatus.BAD_REQUEST, "코드가 유효하지 않습니다."),
	INVALID_SPLIT_AMOUNT(40004, HttpStatus.BAD_REQUEST, "분담 금액이 올바르지 않습니다. 모든 분담자의 금액을 입력해야 하고, 합계가 지출 금액과 같아야 합니다."),
	INVALID_SPLIT_MEMBER(40005, HttpStatus.BAD_REQUEST, "분담자는 여행의 현재 멤버여야 하고 중복될 수 없습니다."),
	INVALID_REVIEW_CHIP(40002, HttpStatus.BAD_REQUEST, "리뷰 칩이 유효하지 않습니다."),
	COURSE_PLACE_LIMIT_EXCEEDED(40003, HttpStatus.BAD_REQUEST, "하루 일정에 담을 수 있는 장소 수를 넘었습니다."),
	INVALID_VOTE_OPTION(40006, HttpStatus.BAD_REQUEST, "투표 항목이 올바르지 않습니다."),
	INVALID_VOTE_END_AT(40007, HttpStatus.BAD_REQUEST, "마감 시각은 지금 이후여야 합니다."),
	MULTIPLE_CHOICE_NOT_ALLOWED(40008, HttpStatus.BAD_REQUEST, "여러 항목을 고를 수 없는 투표입니다."),
	WRONG_PASSWORD(40009, HttpStatus.BAD_REQUEST, "현재 비밀번호가 올바르지 않습니다."),

	// 401 Unauthorized
	LOGIN_FAILED(40100, HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
	UNAUTHORIZED(40101, HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
	INVALID_KAKAO_TOKEN(40102, HttpStatus.UNAUTHORIZED, "카카오 로그인 정보가 유효하지 않습니다. 다시 로그인해 주세요."),
	INVALID_REFRESH_TOKEN(40103, HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
	INVALID_APPLE_CODE(40104, HttpStatus.UNAUTHORIZED, "Apple 로그인 정보가 유효하지 않습니다. 다시 로그인해 주세요."),

	FORBIDDEN(40300, HttpStatus.FORBIDDEN, "권한이 없습니다."),
	HOST_CANNOT_LEAVE(40301, HttpStatus.FORBIDDEN, "방장은 여행에서 나갈 수 없습니다."),
	GUEST_CANNOT_KICK(40302, HttpStatus.FORBIDDEN, "방장만 멤버를 강퇴할 수 있습니다."),
	CANNOT_REJOIN(40303, HttpStatus.FORBIDDEN, "다시 참여할 수 없는 여행입니다."),
	REMOVED_FROM_TRIP(40304, HttpStatus.FORBIDDEN, "여행에서 나갔거나 강퇴되었습니다."),
	NOT_VOTE_CREATOR(40305, HttpStatus.FORBIDDEN, "투표를 만든 사람만 수정·삭제할 수 있습니다."),

	// 404 Not Found
	NOT_FOUND(40400, HttpStatus.NOT_FOUND, "요청한 리소스를 찾을 수 없습니다."),
	MEMBER_NOT_FOUND(40401, HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
	REGION_NOT_FOUND(40402, HttpStatus.NOT_FOUND, "지역을 찾을 수 없습니다."),
	TRIP_NOT_FOUND(40403, HttpStatus.NOT_FOUND, "여행을 찾을 수 없습니다."),
	TRIP_MEMBER_NOT_FOUND(40404, HttpStatus.NOT_FOUND, "여행에 참여 중인 회원이 아닙니다."),
	PLACE_NOT_FOUND(40405, HttpStatus.NOT_FOUND, "장소를 찾을 수 없습니다."),
	BOOKMARK_NOT_FOUND(40406, HttpStatus.NOT_FOUND, "북마크를 찾을 수 없습니다."),
	COURSE_PLACE_NOT_FOUND(40407, HttpStatus.NOT_FOUND, "코스 장소를 찾을 수 없습니다."),
	REVIEW_NOT_FOUND(40408, HttpStatus.NOT_FOUND, "리뷰를 찾을 수 없습니다."),
	COURSE_NOT_FOUND(40409, HttpStatus.NOT_FOUND, "코스를 찾을 수 없습니다."),
	EXPENSE_NOT_FOUND(40410, HttpStatus.NOT_FOUND, "지출 내역을 찾을 수 없습니다."),
	VOTE_NOT_FOUND(40411, HttpStatus.NOT_FOUND, "투표를 찾을 수 없습니다."),
	SETTLEMENT_NOT_FOUND(40412, HttpStatus.NOT_FOUND, "정산 내역을 찾을 수 없습니다."),
	MESSAGE_NOT_FOUND(40414, HttpStatus.NOT_FOUND, "메시지를 찾을 수 없습니다."),


	// 405 Method Not Allowed
	NOTIFICATION_NOT_FOUND(40413, HttpStatus.NOT_FOUND, "알림을 찾을 수 없습니다."),
	METHOD_NOT_ALLOWED(40500, HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),

	// 409 Conflict
	COLLECT_ALREADY_RUNNING(40900, HttpStatus.CONFLICT, "같은 출처의 수집이 이미 실행 중입니다."),
	DUPLICATE_EMAIL(40901, HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
	ALREADY_JOINED(40902, HttpStatus.CONFLICT, "이미 참여 중인 여행입니다."),
	ALREADY_BOOKMARKED_PLACE(40903, HttpStatus.CONFLICT, "이미 북마크 된 장소입니다."),
	VOTE_ENDED(40904, HttpStatus.CONFLICT, "마감된 투표입니다."),
	COURSE_PLAN_OUTDATED(40906, HttpStatus.CONFLICT, "여행 날짜나 지역이 바뀌어 등록할 수 없습니다. 일정을 다시 요청해 주세요."),
	COURSE_PLACE_HAS_EXPENSE(40905, HttpStatus.CONFLICT, "지출이 연결된 장소는 삭제할 수 없습니다."),
	SETTLED_EXPENSE(40907, HttpStatus.CONFLICT, "정산이 완료된 지출은 삭제할 수 없습니다."),
	ALREADY_REPORTED(40908, HttpStatus.CONFLICT, "이미 신고한 글입니다."),

	// 415 Unsupported Media Type
	UNSUPPORTED_MEDIA_TYPE(41500, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 콘텐츠 형식입니다."),

	// 500 Internal Server Error
	INTERNAL_SERVER_ERROR(50000, HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),

	// 502 Bad Gateway
	EXTERNAL_API_ERROR(50200, HttpStatus.BAD_GATEWAY, "외부 API 호출에 실패했습니다.");

	private final int code;
	private final HttpStatus httpStatus;
	private final String message;
}
