package com.traveltogether.global.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;
import com.traveltogether.member.service.MemberService;

/** 인가 설정: 회원가입·로그인·토큰 재발급·로그아웃을 뺀 모든 API는 JWT가 필요하다 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtProvider jwtProvider,
		MemberService memberService,
		@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) throws Exception {
		return http
			// 쿠키 인증을 쓰지 않으므로 CSRF 토큰이 필요 없다.
			.csrf(AbstractHttpConfigurer::disable)
			.cors(Customizer.withDefaults())
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.POST, "/api/v1/members/sign-up", "/api/v1/members/login",
					"/api/v1/members/login/kakao", "/api/v1/members/login/apple").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/trips/invitations/*", "/api/v1/places", "/api/v1/places/*",
					"/api/v1/places/*/reviews").permitAll()
				// 액세스 토큰이 만료된 뒤에도 부른다. 본문의 리프레시 토큰으로 확인한다.
				.requestMatchers(HttpMethod.POST, "/api/v1/members/reissue", "/api/v1/members/logout").permitAll()
				.requestMatchers("/error").permitAll()
				// 채팅 웹소켓 연결. 인증은 연결 뒤 STOMP CONNECT 프레임에서 한다(StompAuthChannelInterceptor).
				.requestMatchers("/ws").permitAll()
				// 지표. 운영 서버의 8081 포트에만 있고 밖에서는 접근할 수 없다(application.properties의 management.server.port).
				.requestMatchers(HttpMethod.GET, "/actuator/prometheus").permitAll()
				.anyRequest().authenticated())
			// 401도 GlobalExceptionHandler를 거쳐 BaseResponseDto 형식으로 내려준다.
			.exceptionHandling(handling -> handling.authenticationEntryPoint((request, response, exception) ->
				exceptionResolver.resolveException(request, response, null,
					new CustomException(ErrorCode.UNAUTHORIZED))))
			.addFilterBefore(new JwtAuthenticationFilter(jwtProvider, memberService), UsernamePasswordAuthenticationFilter.class)
			.build();
	}
}
