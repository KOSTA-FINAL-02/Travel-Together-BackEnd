package com.traveltogether.weather.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import com.traveltogether.weather.enums.OutdoorHazard;

public interface WeatherService {

	/**
	 * 그 위치(x 경도, y 위도)가 date 낮에 야외 활동이 어려운 날씨인지 단기예보로 확인한다. 괜찮으면 비어 있다.
	 * 오늘 17시 발표를 쓰므로 17시 10분이 지난 뒤에, 글피까지의 날짜로 부른다
	 */
	Optional<OutdoorHazard> getOutdoorHazard(BigDecimal x, BigDecimal y, LocalDate today, LocalDate date);
}
