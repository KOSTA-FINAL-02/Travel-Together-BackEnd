package com.traveltogether.assistant.listener;

import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.traveltogether.assistant.service.WeatherRecommendationService;

import lombok.RequiredArgsConstructor;

/** 매일 저녁 8시 30분에 2~3일 뒤 일정의 날씨를 확인한다 */
@Component
@RequiredArgsConstructor
public class WeatherRecommendationScheduler {

	private static final String ZONE = "Asia/Seoul";

	private final WeatherRecommendationService weatherRecommendationService;

	@Scheduled(cron = "0 30 20 * * *", zone = ZONE)
	public void createWeatherRecommendations() {
		weatherRecommendationService.createWeatherRecommendations(LocalDate.now(ZoneId.of(ZONE)));
	}
}
