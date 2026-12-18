package com.traveltogether.ingest.vworld.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * vworld.* in application.properties. The API key comes from VWORLD_API_KEY.
 */
@ConfigurationProperties("vworld")
public record VworldProperties(
		String baseUrl,
		String addressUrl,
		String apiKey,
		int size,
		int maxCallsPerRun,
		List<String> categoryCodes
) {
}
