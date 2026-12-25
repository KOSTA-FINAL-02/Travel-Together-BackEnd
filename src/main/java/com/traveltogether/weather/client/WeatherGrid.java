package com.traveltogether.weather.client;

import java.math.BigDecimal;

/** 기상청 단기예보의 5km 격자 좌표 */
public record WeatherGrid(int nx, int ny) {

	private static final double EARTH_RADIUS_KM = 6371.00877;
	private static final double GRID_KM = 5.0;
	private static final double STANDARD_LATITUDE_1 = Math.toRadians(30.0);
	private static final double STANDARD_LATITUDE_2 = Math.toRadians(60.0);
	private static final double ORIGIN_LONGITUDE = Math.toRadians(126.0);
	private static final double ORIGIN_LATITUDE = Math.toRadians(38.0);
	private static final int ORIGIN_NX = 43;
	private static final int ORIGIN_NY = 136;

	/** 경도(x), 위도(y)를 격자로 바꾼다. 기상청이 정한 람베르트 정각원추도법을 쓴다 */
	public static WeatherGrid from(BigDecimal x, BigDecimal y) {
		double cone = Math.log(Math.cos(STANDARD_LATITUDE_1) / Math.cos(STANDARD_LATITUDE_2))
			/ Math.log(tangent(STANDARD_LATITUDE_2) / tangent(STANDARD_LATITUDE_1));
		double scale = EARTH_RADIUS_KM / GRID_KM * Math.pow(tangent(STANDARD_LATITUDE_1), cone)
			* Math.cos(STANDARD_LATITUDE_1) / cone;
		double originDistance = scale / Math.pow(tangent(ORIGIN_LATITUDE), cone);
		double distance = scale / Math.pow(tangent(Math.toRadians(y.doubleValue())), cone);
		double angle = (Math.toRadians(x.doubleValue()) - ORIGIN_LONGITUDE) * cone;
		return new WeatherGrid(
			(int)Math.floor(distance * Math.sin(angle) + ORIGIN_NX + 0.5),
			(int)Math.floor(originDistance - distance * Math.cos(angle) + ORIGIN_NY + 0.5));
	}

	private static double tangent(double latitude) {
		return Math.tan(Math.PI / 4 + latitude / 2);
	}
}
