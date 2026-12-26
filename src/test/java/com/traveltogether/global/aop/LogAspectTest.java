package com.traveltogether.global.aop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import com.traveltogether.notification.enums.NotificationType;

/** 로그를 외부에 보관하므로, 요청의 글자 값이 로그에 남지 않는지 확인한다 */
@ExtendWith(OutputCaptureExtension.class)
class LogAspectTest {

	private final LogAspect logAspect = new LogAspect();

	private record Split(Long memberId, String memo) {
	}

	private record Request(String email, String accountNum, BigDecimal amount, LocalDate date, NotificationType type,
		Boolean agreed, List<Split> splits, List<String> names, String empty) {
	}

	@AfterEach
	void tearDown() {
		RequestContextHolder.resetRequestAttributes();
	}

	/** 글자는 record와 목록 안에 있어도 가리고, 숫자·날짜·참거짓·enum은 남긴다 */
	@Test
	void maskArgsTest(CapturedOutput output) throws Throwable {
		logAspect.logController(joinPoint(3L, "초대코드",
			new Request("me@test.com", "110123456789", BigDecimal.valueOf(3000), LocalDate.of(2026, 12, 26),
				NotificationType.VOTE_CREATED, true, List.of(new Split(7L, "비밀메모")), List.of("홍길동"), null)));

		assertThat(output).contains("args=[3, ****, Request[email=****, accountNum=****, amount=3000, date=2026-12-26, "
			+ "type=VOTE_CREATED, agreed=true, splits=[Split[memberId=7, memo=****]], names=[****], empty=null]]");
		assertThat(output).doesNotContain("me@test.com", "110123456789", "초대코드", "비밀메모", "홍길동");
	}

	/** 주소와 쿼리의 값(초대 코드, 검색어)이 아니라 주소 틀을 남긴다 */
	@Test
	void requestPatternTest(CapturedOutput output) throws Throwable {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/trips/invitations/SECRET1");
		request.setQueryString("keyword=SECRET2");
		request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,
			"/api/v1/trips/invitations/{invitation_code}");
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

		logAspect.logController(joinPoint("SECRET1", "SECRET2"));

		assertThat(output).contains("[REQ] GET /api/v1/trips/invitations/{invitation_code} ");
		assertThat(output).doesNotContain("SECRET");
	}

	private ProceedingJoinPoint joinPoint(Object... args) {
		Signature signature = mock(Signature.class);
		when(signature.getDeclaringType()).thenReturn(LogAspectTest.class);
		when(signature.getName()).thenReturn("test");
		ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
		when(joinPoint.getSignature()).thenReturn(signature);
		when(joinPoint.getArgs()).thenReturn(Arrays.copyOf(args, args.length, Object[].class));
		return joinPoint;
	}
}
