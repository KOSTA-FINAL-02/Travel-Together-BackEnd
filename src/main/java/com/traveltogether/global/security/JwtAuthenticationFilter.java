package com.traveltogether.global.security;

import java.io.IOException;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.traveltogether.global.exception.CustomException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/** Authorization 헤더의 Bearer 토큰을 검증해 CustomMemberDetails를 인증 정보로 등록한다 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private static final String BEARER_PREFIX = "Bearer ";

	private final JwtProvider jwtProvider;

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
		FilterChain filterChain) throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		// 인증 스킴 이름은 대소문자를 구분하지 않는다(RFC 7235). 토큰 부분은 그대로 쓴다.
		if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
			try {
				Long memberId = jwtProvider.getMemberId(header.substring(BEARER_PREFIX.length()));
				SecurityContext context = SecurityContextHolder.createEmptyContext();
				CustomMemberDetails details = new CustomMemberDetails(memberId);
				context.setAuthentication(
					UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities()));
				SecurityContextHolder.setContext(context);
			} catch (CustomException exception) {
				// 인증 정보를 비워 둔다. 인증이 필요한 요청이면 SecurityConfig에서 401로 응답한다.
				SecurityContextHolder.clearContext();
			}
		}
		filterChain.doFilter(request, response);
	}
}
