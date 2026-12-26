package com.traveltogether.weather.service.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.DoubleStream;

import org.springframework.stereotype.Service;

import com.traveltogether.weather.client.WeatherClient;
import com.traveltogether.weather.client.WeatherGrid;
import com.traveltogether.weather.enums.OutdoorHazard;
import com.traveltogether.weather.service.WeatherService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WeatherServiceImpl implements WeatherService {

	/** 낮으로 보는 예보 시각 (09시부터 20시까지) */
	private static final String DAY_START = "0900";
	private static final String DAY_END = "2000";
	/** 나쁜 날씨가 낮에 합계 이 시간 이상이면 야외 활동이 어렵다고 본다. 이어지지 않아도 된다 */
	private static final int MIN_HAZARD_HOURS = 3;
	private static final int MIN_RAIN_PROBABILITY = 60;

	/** 시간당 강수량(mm), 적설(cm)의 기준과 그에 해당하는 등급(예보의 마지막 날) */
	private static final double HEAVY_RAIN = 3;
	private static final int HEAVY_RAIN_LEVEL = 2;
	private static final double HEAVY_SNOW = 1;
	private static final int HEAVY_SNOW_LEVEL = 2;

	/** 하루 최고기온과 최저기온(도)의 기준. 덥거나 추운 정도에 따라 두 단계로 나눈다 */
	private static final double SEVERE_HEAT_TEMPERATURE = 35;
	private static final double HEAT_TEMPERATURE = 31;
	private static final double COLD_TEMPERATURE = 0;
	private static final double SEVERE_COLD_TEMPERATURE = -10;

	private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)?");

	private final WeatherClient weatherClient;

	@Override
	public Optional<OutdoorHazard> getOutdoorHazard(BigDecimal x, BigDecimal y, LocalDate today, LocalDate date) {
		Map<OutdoorHazard, Integer> hours = new EnumMap<>(OutdoorHazard.class);
		Map<String, Map<String, String>> forecast = weatherClient.fetchForecast(WeatherGrid.from(x, y), today, date);
		forecast.forEach((time, values) -> {
			if (time.compareTo(DAY_START) >= 0 && time.compareTo(DAY_END) <= 0) {
				addHours(hours, values);
			}
		});
		return hours.entrySet().stream()
			.filter(entry -> entry.getValue() >= MIN_HAZARD_HOURS)
			.map(Map.Entry::getKey)
			.findFirst()
			.or(() -> getTemperatureHazard(forecast));
	}

	/** 최고기온(TMX)과 최저기온(TMN)은 하루에 한 시각에만 들어 있다 */
	private Optional<OutdoorHazard> getTemperatureHazard(Map<String, Map<String, String>> forecast) {
		if (getTemperatures(forecast, "TMX").anyMatch(temperature -> temperature >= SEVERE_HEAT_TEMPERATURE)) {
			return Optional.of(OutdoorHazard.SEVERE_HEAT);
		}
		if (getTemperatures(forecast, "TMN").anyMatch(temperature -> temperature <= SEVERE_COLD_TEMPERATURE)) {
			return Optional.of(OutdoorHazard.SEVERE_COLD);
		}
		if (getTemperatures(forecast, "TMX").anyMatch(temperature -> temperature >= HEAT_TEMPERATURE)) {
			return Optional.of(OutdoorHazard.HEAT);
		}
		if (getTemperatures(forecast, "TMN").anyMatch(temperature -> temperature <= COLD_TEMPERATURE)) {
			return Optional.of(OutdoorHazard.COLD);
		}
		return Optional.empty();
	}

	private DoubleStream getTemperatures(Map<String, Map<String, String>> forecast, String category) {
		return forecast.values().stream()
			.map(values -> values.get(category))
			.filter(Objects::nonNull)
			.mapToDouble(Double::parseDouble);
	}

	/** 예보의 마지막 날은 3시간 간격이고 강수량·적설이 수치 대신 등급(강수량이 단위 없는 숫자)으로 온다 */
	private void addHours(Map<OutdoorHazard, Integer> hours, Map<String, String> values) {
		boolean isLevel = values.getOrDefault("PCP", "").matches("\\d+");
		int slotHours = isLevel ? 3 : 1;
		boolean isLikely = toNumber(values.get("POP")) >= MIN_RAIN_PROBABILITY;
		if (isLikely && toNumber(values.get("PCP")) >= (isLevel ? HEAVY_RAIN_LEVEL : HEAVY_RAIN)) {
			hours.merge(OutdoorHazard.RAIN, slotHours, Integer::sum);
		}
		if (isLikely && toNumber(values.get("SNO")) >= (isLevel ? HEAVY_SNOW_LEVEL : HEAVY_SNOW)) {
			hours.merge(OutdoorHazard.SNOW, slotHours, Integer::sum);
		}
	}

	/** "강수없음"과 "1mm 미만"은 0, "30.0~50.0mm"는 앞의 수로 읽는다 */
	private double toNumber(String value) {
		if (value == null || value.contains("미만")) {
			return 0;
		}
		Matcher matcher = NUMBER.matcher(value);
		return matcher.find() ? Double.parseDouble(matcher.group()) : 0;
	}
}
