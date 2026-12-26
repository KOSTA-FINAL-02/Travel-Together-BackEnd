package com.traveltogether.weather.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.traveltogether.weather.client.WeatherClient;
import com.traveltogether.weather.enums.OutdoorHazard;
import com.traveltogether.weather.service.impl.WeatherServiceImpl;

class WeatherServiceTest {

	/** 낮에 시간당 3mm 이상의 비가 3시간 이상이면 어려운 날이다 */
	@Test
	void heavyRainTest() {
		assertThat(hazard(Map.of("0900", slot("60", "3.0mm", "적설없음"), "1000",
			slot("80", "30.0~50.0mm", "적설없음"), "1100", slot("70", "50.0mm 이상", "적설없음"))))
			.isEqualTo(OutdoorHazard.RAIN);
	}

	/** 비가 끊겨서 와도 낮에 온 시간을 합쳐 3시간 이상이면 어려운 날이다 */
	@Test
	void intermittentRainTest() {
		assertThat(hazard(slots("0900", "1200", "1800", slot("60", "3.0mm", "적설없음")))).isEqualTo(OutdoorHazard.RAIN);
	}

	/** 약한 비, 낮은 강수확률, 짧은 비, 밤에 오는 비는 괜찮다 */
	@Test
	void lightRainTest() {
		assertThat(hazard(slots("0900", "1000", "1100", slot("90", "1mm 미만", "0.5cm 미만")))).isNull();
		assertThat(hazard(slots("0900", "1000", "1100", slot("50", "10.0mm", "적설없음")))).isNull();
		assertThat(hazard(Map.of("0900", slot("90", "10.0mm", "적설없음")))).isNull();
		assertThat(hazard(slots("2100", "2200", "2300", slot("90", "10.0mm", "적설없음")))).isNull();
	}

	/** 낮에 시간당 1cm 이상의 눈이 3시간 이상이면 어려운 날이다 */
	@Test
	void heavySnowTest() {
		assertThat(hazard(slots("0900", "1000", "1100", slot("60", "1.0mm", "1.5cm"))))
			.isEqualTo(OutdoorHazard.SNOW);
	}

	/** 예보의 마지막 날은 3시간 간격의 등급이다. 강수량 2는 등급이지 2mm가 아니다 */
	@Test
	void levelTest() {
		assertThat(hazard(Map.of("0900", slot("60", "2", "0")))).isEqualTo(OutdoorHazard.RAIN);
		assertThat(hazard(Map.of("0900", slot("60", "1", "0")))).isNull();
		assertThat(hazard(Map.of("0900", slot("60", "0", "2")))).isEqualTo(OutdoorHazard.SNOW);
	}

	/** 최고기온 31도 이상은 더위, 35도 이상은 심한 더위다. 낮이 아닌 시각에 있어도 읽는다 */
	@Test
	void heatTest() {
		assertThat(hazard(temperatures("26.0", "35.0"))).isEqualTo(OutdoorHazard.SEVERE_HEAT);
		assertThat(hazard(temperatures("26.0", "34.0"))).isEqualTo(OutdoorHazard.HEAT);
		assertThat(hazard(temperatures("26.0", "31.0"))).isEqualTo(OutdoorHazard.HEAT);
		assertThat(hazard(temperatures("26.0", "30.0"))).isNull();
	}

	/** 최저기온 0도 이하는 추위, 영하 10도 이하는 심한 추위다 */
	@Test
	void coldTest() {
		assertThat(hazard(temperatures("-10.0", "-3.0"))).isEqualTo(OutdoorHazard.SEVERE_COLD);
		assertThat(hazard(temperatures("-9.0", "-3.0"))).isEqualTo(OutdoorHazard.COLD);
		assertThat(hazard(temperatures("0.0", "8.0"))).isEqualTo(OutdoorHazard.COLD);
		assertThat(hazard(temperatures("1.0", "8.0"))).isNull();
	}

	/** 비와 더위가 겹치면 비를 알린다 */
	@Test
	void rainBeforeHeatTest() {
		assertThat(hazard(Map.of("0900", slot("60", "2", "0"), "1500", Map.of("TMX", "36.0"))))
			.isEqualTo(OutdoorHazard.RAIN);
	}

	private OutdoorHazard hazard(Map<String, Map<String, String>> forecast) {
		WeatherClient weatherClient = mock(WeatherClient.class);
		when(weatherClient.fetchForecast(any(), any(), any())).thenReturn(new TreeMap<>(forecast));
		LocalDate today = LocalDate.of(2026, 12, 25);
		return new WeatherServiceImpl(weatherClient)
			.getOutdoorHazard(new BigDecimal("126.98"), new BigDecimal("37.57"), today, today.plusDays(2))
			.orElse(null);
	}

	private Map<String, Map<String, String>> temperatures(String min, String max) {
		return Map.of("0600", Map.of("TMN", min), "1500", Map.of("TMX", max));
	}

	private Map<String, Map<String, String>> slots(String first, String second, String third,
		Map<String, String> slot) {
		return Map.of(first, slot, second, slot, third, slot);
	}

	private Map<String, String> slot(String probability, String rain, String snow) {
		return Map.of("POP", probability, "PCP", rain, "SNO", snow);
	}
}
