package com.traveltogether.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** expo-push.* 설정. accessToken은 Expo에서 강화된 푸시 보안을 켰을 때만 필요하다 */
@ConfigurationProperties("expo-push")
public record ExpoPushProperties(String baseUrl, String accessToken) {
}
