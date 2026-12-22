package com.traveltogether.global.aop;

import java.lang.reflect.RecordComponent;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.response.BaseResponseDto;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * 컨트롤러·서비스 구현체 호출 로그.
 * 컨트롤러는 INFO로 요청([REQ])·응답([RES])·예외([ERR]), 서비스 구현체는 DEBUG로 메서드 이름과 소요 시간을 남긴다.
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

	/** HTTP 요청이면 "메서드 URI", STOMP 메시지 처리면 "STOMP" */
	private String request() {
		if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
			HttpServletRequest request = attributes.getRequest();
			String query = request.getQueryString();
			return request.getMethod() + " " + request.getRequestURI() + (query == null ? "" : "?" + query);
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

	/** 요청·응답·인증 객체는 빼고, record는 password·token이 들어간 필드를 가린다 */
	private String args(Object[] args) {
		List<String> values = new ArrayList<>();
		for (Object arg : args) {
			if (arg instanceof ServletRequest || arg instanceof ServletResponse || arg instanceof UserDetails
				|| arg instanceof Principal) {
				continue;
			}
			values.add(arg != null && arg.getClass().isRecord() ? maskRecord((Record)arg) : String.valueOf(arg));
		}
		return values.toString();
	}

	/** record의 toString과 같은 모양으로 만들되 이름에 password나 token이 들어간 필드는 **** */
	private String maskRecord(Record record) {
		List<String> fields = new ArrayList<>();
		for (RecordComponent component : record.getClass().getRecordComponents()) {
			String name = component.getName();
			String lowerName = name.toLowerCase(Locale.ROOT);
			Object value;
			if (lowerName.contains("password") || lowerName.contains("token")) {
				value = MASK;
			} else {
				try {
					value = component.getAccessor().invoke(record);
				} catch (ReflectiveOperationException e) {
					value = "?";
				}
			}
			fields.add(name + "=" + value);
		}
		return record.getClass().getSimpleName() + "[" + String.join(", ", fields) + "]";
	}

	private long elapsedMillis(long start) {
		return (System.nanoTime() - start) / 1_000_000;
	}
}
