package com.traveltogether.ingest.tourapi.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * tour-api.* in application.properties. The service key comes from TOUR_API_SERVICE_KEY.
 */
@ConfigurationProperties("tour-api")
public record TourApiProperties(
		String baseUrl,
		String serviceKey,
		String mobileOs,
		String mobileApp,
		int numOfRows,
		int maxCallsPerRun,
		String arrange,
		List<String> contentTypeIds
) {
}
