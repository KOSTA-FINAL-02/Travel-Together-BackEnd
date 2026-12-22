package com.traveltogether.member.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** kakao.* 설정. appId는 카카오 개발자 콘솔의 앱 ID(숫자)이고, 앱 키가 아니다 */
@ConfigurationProperties("kakao")
public record KakaoProperties(String baseUrl, Long appId) {
}
