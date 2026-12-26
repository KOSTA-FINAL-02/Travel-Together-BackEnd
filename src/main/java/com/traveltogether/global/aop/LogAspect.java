package com.traveltogether.global.aop;

import java.lang.reflect.RecordComponent;
import java.security.Principal;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.response.BaseResponseDto;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * 컨트롤러·서비스 구현체 호출 로그.
 * 컨트롤러는 INFO로 요청([REQ])·응답([RES])·예외([ERR]), 서비스 구현체는 DEBUG로 메서드 이름과 소요 시간을 남긴다.
 * 요청 값은 숫자·날짜 같은 것만 남기고 글자는 가린다.
 * 서비스 로그는 logging.level.com.traveltogether.global.aop를 INFO로 올리면 꺼진다. ingest는 자체 로그가 있어 제외한다.
 * 예외는 남긴 뒤 다시 던지고, 응답은 GlobalExceptionHandler가 만든다.
 */
@Slf4j
@Aspect
@Component
public class LogAspect {

	private static final String MASK = "****";

	@Pointcut("within(com.traveltogether..controller..*) && !within(com.traveltogether.ingest..*)"
		+ " && !@annotation(org.springframework.messaging.handler.annotation.MessageExceptionHandler)")
	private void controller() {
	}

	@Pointcut("within(com.traveltogether..service.impl..*) && !within(com.traveltogether.ingest..*)")
	private void serviceImpl() {
	}

	@Around("controller()")
	public Object logController(ProceedingJoinPoint joinPoint) throws Throwable {
		String target = target(joinPoint);
		log.info("[REQ] {} {} member={} args={}", request(), target, memberId(joinPoint.getArgs()),
			args(joinPoint.getArgs()));
		long start = System.nanoTime();
		try {
			Object result = joinPoint.proceed();
			log.info("[RES] {} {} ({}ms)", target, response(result), elapsedMillis(start));
			return result;
		} catch (CustomException e) {
			log.warn("[ERR] {} CustomException code={} ({}ms)", target, e.getErrorCode().getCode(),
				elapsedMillis(start));
			throw e;
		} catch (Throwable e) {
			log.warn("[ERR] {} {}: {} ({}ms)", target, e.getClass().getSimpleName(), e.getMessage(),
				elapsedMillis(start));
			throw e;
		}
	}

	@Around("serviceImpl()")
	public Object logService(ProceedingJoinPoint joinPoint) throws Throwable {
		if (!log.isDebugEnabled()) {
			return joinPoint.proceed();
		}
		long start = System.nanoTime();
		try {
			Object result = joinPoint.proceed();
			log.debug("[SVC] {} ({}ms)", target(joinPoint), elapsedMillis(start));
			return result;
		} catch (Throwable e) {
			log.debug("[SVC] {} threw {} ({}ms)", target(joinPoint), e.getClass().getSimpleName(),
				elapsedMillis(start));
			throw e;
		}
	}

	/** 클래스이름.메서드이름 */
	private String target(ProceedingJoinPoint joinPoint) {
		return joinPoint.getSignature().getDeclaringType().getSimpleName() + "." + joinPoint.getSignature().getName();
	}

	/** HTTP 요청이면 "메서드 주소 틀"(예: GET /api/v1/trips/{trip_id}), STOMP 메시지 처리면 "STOMP". 주소의 값은 args에 남는다 */
	private String request() {
		if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
			HttpServletRequest request = attributes.getRequest();
			return request.getMethod() + " " + request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
		}
		return "STOMP";
	}

	/** ResponseEntity면 HTTP 상태와 BaseResponseDto code만 남긴다. 응답 data는 클 수 있어 남기지 않는다 */
	private String response(Object result) {
		if (result instanceof ResponseEntity<?> entity) {
			String code = entity.getBody() instanceof BaseResponseDto<?> body ? " code=" + body.code() : "";
			return "status=" + entity.getStatusCode().value() + code;
		}
		return "done";
	}

	/** 인증된 회원 id. 인수에 인증 객체가 없으면 - */
	private String memberId(Object[] args) {
		for (Object arg : args) {
			if (arg instanceof UserDetails details) {
				return details.getUsername();
			}
			if (arg instanceof Principal principal) {
				return principal.getName();
			}
		}
		return "-";
	}

	/** 요청·응답·인증 객체는 뺀다 */
	private String args(Object[] args) {
		return Arrays.stream(args)
			.filter(arg -> !(arg instanceof ServletRequest || arg instanceof ServletResponse
				|| arg instanceof UserDetails || arg instanceof Principal))
			.map(this::mask)
			.toList()
			.toString();
	}

	/**
	 * 숫자·날짜·참거짓·enum만 그대로 남기고 나머지는 ****. 로그를 외부(Grafana Cloud)에 보관하므로
	 * 이메일·계좌번호·채팅 내용이 남지 않게 한다. record와 목록은 안의 값을 하나씩 본다
	 */
	private String mask(Object value) {
		return switch (value) {
			case null -> "null";
			case Number number -> number.toString();
			case Boolean bool -> bool.toString();
			case Enum<?> constant -> constant.name();
			case TemporalAccessor date -> date.toString();
			case Collection<?> values -> values.stream().map(this::mask).toList().toString();
			case Record record -> maskRecord(record);
			default -> MASK;
		};
	}

	/** record의 toString과 같은 모양 */
	private String maskRecord(Record record) {
		List<String> fields = new ArrayList<>();
		for (RecordComponent component : record.getClass().getRecordComponents()) {
			String value;
			try {
				value = mask(component.getAccessor().invoke(record));
			} catch (ReflectiveOperationException e) {
				value = "?";
			}
			fields.add(component.getName() + "=" + value);
		}
		return record.getClass().getSimpleName() + "[" + String.join(", ", fields) + "]";
	}

	private long elapsedMillis(long start) {
		return (System.nanoTime() - start) / 1_000_000;
	}
}
