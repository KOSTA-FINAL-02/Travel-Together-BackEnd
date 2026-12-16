package com.traveltogether.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	// 400 Bad Request
	INVALID_INPUT(40000, HttpStatus.BAD_REQUEST, "잘못된 입력값입니다."),

	// 404 Not Found
	NOT_FOUND(40400, HttpStatus.NOT_FOUND, "요청한 리소스를 찾을 수 없습니다."),

	// 500 Internal Server Error
	INTERNAL_SERVER_ERROR(50000, HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다.");

	private final int code;
	private final HttpStatus httpStatus;
	private final String message;
}
