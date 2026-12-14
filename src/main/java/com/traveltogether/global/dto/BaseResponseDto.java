package com.traveltogether.global.dto;

import com.traveltogether.global.exception.ErrorCode;

public record BaseResponseDto<T>(int code, String message, T data) {

	public static <T> BaseResponseDto<T> ok(T data) {
		return new BaseResponseDto<>(20000, "요청에 성공했습니다.", data);
	}

	public static BaseResponseDto<Void> created(String message) {
		return new BaseResponseDto<>(20100, message, null);
	}

	public static BaseResponseDto<Void> error(ErrorCode errorCode) {
		return new BaseResponseDto<>(errorCode.getCode(), errorCode.getMessage(), null);
	}
}
