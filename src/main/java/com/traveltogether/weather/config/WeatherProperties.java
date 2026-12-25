package com.traveltogether.weather.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** weather-api.* 설정 */
@ConfigurationProperties("weather-api")
public record WeatherProperties(String baseUrl, String serviceKey) {
}
