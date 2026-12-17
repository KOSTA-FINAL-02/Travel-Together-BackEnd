package com.traveltogether.global.exception;

import org.aspectj.weaver.ast.Not;
import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	// 400 Bad Request
	INVALID_INPUT(40000, HttpStatus.BAD_REQUEST, "잘못된 입력값입니다."),
	INVALID_INVITATION_CODE(40001, HttpStatus.BAD_REQUEST, "코드가 유효하지 않습니다."),

	// 401 Unauthorized
	LOGIN_FAILED(40100, HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
	UNAUTHORIZED(40101, HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),

	FORBIDDEN(40300, HttpStatus.FORBIDDEN, "권한이 없습니다."),

	// 404 Not Found
	NOT_FOUND(40400, HttpStatus.NOT_FOUND, "요청한 리소스를 찾을 수 없습니다."),
	MEMBER_NOT_FOUND(40401, HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
	REGION_NOT_FOUND(40402, HttpStatus.NOT_FOUND, "지역을 찾을 수 없습니다."),
	TRIP_NOT_FOUND(40403, HttpStatus.NOT_FOUND, "여행을 찾을 수 없습니다."),


	// 405 Method Not Allowed
	METHOD_NOT_ALLOWED(40500, HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),

	// 409 Conflict
	COLLECT_ALREADY_RUNNING(40900, HttpStatus.CONFLICT, "같은 출처의 수집이 이미 실행 중입니다."),
	DUPLICATE_EMAIL(40901, HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
	ALREADY_JOINED(40902, HttpStatus.CONFLICT, "이미 참여 중인 여행입니다."),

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
