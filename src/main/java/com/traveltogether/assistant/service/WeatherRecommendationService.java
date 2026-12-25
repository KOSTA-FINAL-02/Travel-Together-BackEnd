package com.traveltogether.assistant.service;

import java.time.LocalDate;

public interface WeatherRecommendationService {

	/**
	 * 2~3일 뒤 일정에 실외 장소가 있고 날씨가 나쁘면, 멤버마다 비서 대화에 실내 장소 추천을 남기고 알린다.
	 * 같은 일차의 같은 날짜는 한 번만 추천한다
	 */
	void createWeatherRecommendations(LocalDate today);
}
