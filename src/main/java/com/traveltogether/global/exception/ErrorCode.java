package com.traveltogether.global.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	INVALID_REQUEST(40000, HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
	LOGIN_FAILED(40100, HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
	DUPLICATE_EMAIL(40900, HttpStatus.CONFLICT, "이미 가입된 이메일입니다.");

	private final int code;
	private final HttpStatus httpStatus;
	private final String message;
}
