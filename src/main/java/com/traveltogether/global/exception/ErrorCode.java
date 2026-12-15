package com.traveltogether.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	INVALID_REQUEST(40000, HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
	LOGIN_FAILED(40100, HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
	METHOD_NOT_ALLOWED(40500, HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 HTTP 메서드입니다."),
	DUPLICATE_EMAIL(40900, HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
	UNSUPPORTED_MEDIA_TYPE(41500, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 Content-Type입니다.");

	private final int code;
	private final HttpStatus httpStatus;
	private final String message;
}
