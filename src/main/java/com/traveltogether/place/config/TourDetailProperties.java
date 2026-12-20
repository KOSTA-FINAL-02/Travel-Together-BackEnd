package com.traveltogether.place.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * tour-api.* 중 장소 상세 실시간 호출에 쓰는 값. 수집용(ingest)과 같은 키를 읽되 별도로 바인딩한다.
 */
@ConfigurationProperties("tour-api")
public record TourDetailProperties(String baseUrl, String serviceKey, String mobileOs, String mobileApp) {
}
