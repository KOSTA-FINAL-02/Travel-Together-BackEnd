package com.traveltogether.global.response;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.traveltogether.global.exception.ErrorCode;

public record BaseResponseDto<T>(int code, String message, T data) {

	private static final int OK_CODE = 20000;
	private static final int CREATED_CODE = 20100;
	private static final String OK_MESSAGE = "요청에 성공했습니다.";

	public static <T> ResponseEntity<BaseResponseDto<T>> ok(T data) {
		return ResponseEntity.status(HttpStatus.OK).body(new BaseResponseDto<>(OK_CODE, OK_MESSAGE, data));
	}

	public static ResponseEntity<BaseResponseDto<Long>> created(Long id, String message) {
		return ResponseEntity.status(HttpStatus.CREATED).body(new BaseResponseDto<>(CREATED_CODE, message, id));
	}

	public static ResponseEntity<BaseResponseDto<Void>> error(ErrorCode errorCode) {
		return error(errorCode, errorCode.getMessage());
	}

	public static ResponseEntity<BaseResponseDto<Void>> error(ErrorCode errorCode, String message) {
		return ResponseEntity.status(errorCode.getHttpStatus())
			.body(new BaseResponseDto<>(errorCode.getCode(), message, null));
	}
}
