package com.traveltogether.global.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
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

	// Allow, Accept 헤더는 클라이언트가 올바른 요청을 다시 보내는 데 필요하므로 그대로 전달한다.
	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<BaseResponseDto<Void>> handleMethodNotAllowed(
		HttpRequestMethodNotSupportedException exception) {
		return ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.getHttpStatus())
			.headers(exception.getHeaders())
			.body(BaseResponseDto.error(ErrorCode.METHOD_NOT_ALLOWED));
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<BaseResponseDto<Void>> handleUnsupportedMediaType(
		HttpMediaTypeNotSupportedException exception) {
		return ResponseEntity.status(ErrorCode.UNSUPPORTED_MEDIA_TYPE.getHttpStatus())
			.headers(exception.getHeaders())
			.body(BaseResponseDto.error(ErrorCode.UNSUPPORTED_MEDIA_TYPE));
	}

	private ResponseEntity<BaseResponseDto<Void>> toResponse(ErrorCode errorCode) {
		return ResponseEntity.status(errorCode.getHttpStatus()).body(BaseResponseDto.error(errorCode));
	}
}
