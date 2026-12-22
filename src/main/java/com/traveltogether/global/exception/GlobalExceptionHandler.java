package com.traveltogether.global.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.traveltogether.global.response.BaseResponseDto;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(CustomException.class)
	public ResponseEntity<BaseResponseDto<Void>> handleCustomException(CustomException e) {
		ErrorCode errorCode = e.getErrorCode();
		return BaseResponseDto.error(errorCode);
	}

	// @Valid 검증 실패: 첫 번째 필드 오류 메시지를 그대로 내려준다
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<BaseResponseDto<Void>> handleValidationException(MethodArgumentNotValidException e) {
		ErrorCode errorCode = ErrorCode.INVALID_INPUT;
		FieldError fieldError = e.getBindingResult().getFieldError();
		String message = (fieldError != null) ? fieldError.getDefaultMessage() : errorCode.getMessage();
		return BaseResponseDto.error(errorCode, message);
	}

	// JSON 형식 오류, 경로 변수·쿼리 파라미터 타입 불일치, 필수 쿼리 파라미터 누락
	@ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
		MissingServletRequestParameterException.class})
	public ResponseEntity<BaseResponseDto<Void>> handleBadRequest(Exception e) {
		ErrorCode errorCode = ErrorCode.INVALID_INPUT;
		return BaseResponseDto.error(errorCode);
	}

	// 없는 URL 요청
	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<BaseResponseDto<Void>> handleNoResourceFound(NoResourceFoundException e) {
		ErrorCode errorCode = ErrorCode.NOT_FOUND;
		return BaseResponseDto.error(errorCode);
	}

	// 지원하지 않는 메서드·Content-Type. 스프링이 정한 헤더(Allow 등)를 함께 내려준다
	@ExceptionHandler({HttpRequestMethodNotSupportedException.class, HttpMediaTypeNotSupportedException.class})
	public ResponseEntity<BaseResponseDto<Void>> handleUnsupported(Exception e) {
		ErrorCode errorCode = (e instanceof HttpRequestMethodNotSupportedException)
			? ErrorCode.METHOD_NOT_ALLOWED : ErrorCode.UNSUPPORTED_MEDIA_TYPE;
		return ResponseEntity.status(errorCode.getHttpStatus())
			.headers(((ErrorResponse)e).getHeaders())
			.body(BaseResponseDto.error(errorCode).getBody());
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<BaseResponseDto<Void>> handleException(Exception e) {
		log.error("처리하지 못한 예외", e);
		ErrorCode errorCode = ErrorCode.INTERNAL_SERVER_ERROR;
		return BaseResponseDto.error(errorCode);
	}
}
