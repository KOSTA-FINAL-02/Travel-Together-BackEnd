package com.traveltogether.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    /**
     * 웹 브라우저에서 실행한 로컬 앱(Expo web)의 요청을 허용한다.
     * iOS·Android 앱은 CORS의 영향을 받지 않는다.
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
            .allowedOrigins("http://localhost:8081")
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE");
    }
}
