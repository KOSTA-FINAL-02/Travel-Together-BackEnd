package com.traveltogether.assistant.event;

/** 날씨 때문에 AI 비서가 실내 장소를 추천했다. memberId는 추천을 받은 회원, content는 알림 문구 */
public record WeatherRecommendedEvent(Long tripId, Long courseId, Long memberId, String content) {
}
