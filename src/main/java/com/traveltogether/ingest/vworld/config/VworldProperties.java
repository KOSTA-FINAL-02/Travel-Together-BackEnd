package com.traveltogether.ingest.vworld.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * vworld.* in application.properties. The API key comes from VWORLD_API_KEY.
 */
@ConfigurationProperties("vworld")
public record VworldProperties(
        String baseUrl,
        String apiKey,
        int size,
        int maxCallsPerRun,
        List<String> categoryCodes
) {
}
