package com.traveltogether.global.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.traveltogether.global.dto.BaseResponseDto;

@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(CustomException.class)
	public ResponseEntity<BaseResponseDto<Void>> handleCustomException(CustomException exception) {
		return toResponse(exception.getErrorCode());
	}

	@ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
	public ResponseEntity<BaseResponseDto<Void>> handleInvalidRequest(Exception exception) {
		return toResponse(ErrorCode.INVALID_REQUEST);
	}

	private ResponseEntity<BaseResponseDto<Void>> toResponse(ErrorCode errorCode) {
		return ResponseEntity.status(errorCode.getHttpStatus()).body(BaseResponseDto.error(errorCode));
	}
}
