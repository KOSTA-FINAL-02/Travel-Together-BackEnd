package com.traveltogether.weather.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 야외 활동이 어려운 이유. 겹치면 먼저 적힌 것을 알린다 */
@Getter
@RequiredArgsConstructor
public enum OutdoorHazard {
	RAIN("비가 많이 올"),
	SNOW("눈이 많이 올"),
	SEVERE_HEAT("많이 더울"),
	SEVERE_COLD("많이 추울"),
	HEAT("더울"),
	COLD("추울");

	/** "~ 것 같아요" 앞에 붙는 말 */
	private final String description;
}
