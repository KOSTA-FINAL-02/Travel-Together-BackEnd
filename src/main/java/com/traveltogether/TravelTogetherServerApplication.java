package com.traveltogether;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;

// Boot 기본 Security 설정(임시 계정, 폼 로그인)은 끄고 global/security/SecurityConfig를 쓴다.
@SpringBootApplication(exclude = {
	SecurityAutoConfiguration.class,
	UserDetailsServiceAutoConfiguration.class,
	ServletWebSecurityAutoConfiguration.class
})
public class TravelTogetherServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(TravelTogetherServerApplication.class, args);
	}

}
