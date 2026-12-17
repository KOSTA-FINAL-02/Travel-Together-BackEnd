package com.traveltogether;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;

// JWT 필터를 붙이기 전까지 모든 API가 막히지 않도록 Security 기본 설정을 끈다.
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
