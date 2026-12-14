package com.traveltogether.global.dto;

import org.springframework.http.HttpStatus;

public record BaseResponseDto<T>(
    int code,
    String message,
    T data
) {

    public static <T> BaseResponseDto<T> ok(T data) {
        return new BaseResponseDto<>(HttpStatus.OK.value(), "요청에 성공했습니다.", data);
    }

    public static <T> BaseResponseDto<T> created(String message, T data) {
        return new BaseResponseDto<>(HttpStatus.CREATED.value(), message, data);
    }
}
