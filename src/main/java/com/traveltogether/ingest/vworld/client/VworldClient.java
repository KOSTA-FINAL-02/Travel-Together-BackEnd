package com.traveltogether.ingest.vworld.client;

import com.traveltogether.ingest.vworld.config.VworldProperties;
import com.traveltogether.ingest.vworld.dto.VworldItem;
import com.traveltogether.ingest.vworld.dto.VworldPage;
import com.traveltogether.ingest.vworld.dto.VworldResponse;
import com.traveltogether.ingest.common.CollectException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * VWorld search API 2.0 client (type=place, category only, no query).
 */
@Component
@EnableConfigurationProperties(VworldProperties.class)
public class VworldClient {

    private static final Logger log = LoggerFactory.getLogger(VworldClient.class);

    private final VworldProperties properties;
    private final RestClient restClient;
    private final ObjectReader responseReader;

    public VworldClient(VworldProperties properties, RestClient.Builder restClientBuilder, JsonMapper jsonMapper) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
        this.responseReader = jsonMapper.readerFor(VworldResponse.class)
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY,
                        DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                // VWorld sometimes sends raw control chars (CR) and invalid escapes (e.g. \다) inside strings
                .with(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS)
                .with(JsonReadFeature.ALLOW_BACKSLASH_ESCAPING_ANY_CHARACTER);
    }

    /** One page of places in a category code. */
    public VworldPage searchPlaces(String categoryCode, int page, int size) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new CollectException("VWORLD_API_KEY is not set. Check backend/.env.");
        }

        URI uri = UriComponentsBuilder.fromUriString(properties.baseUrl())
                .queryParam("service", "search")
                .queryParam("request", "search")
                .queryParam("version", "2.0")
                .queryParam("type", "place")
                .queryParam("format", "json")
                .queryParam("errorFormat", "json")
                .queryParam("key", "{key}")
                .queryParam("category", "{category}")
                .queryParam("page", page)
                .queryParam("size", size)
                .encode()
                .buildAndExpand(Map.of("key", properties.apiKey(), "category", categoryCode))
                .toUri();

        log.info("VWorld call: search type=place category={} page={} size={}", categoryCode, page, size);
        String body = restClient.get().uri(uri).retrieve().body(String.class);
        return parse(body);
    }

    private VworldPage parse(String body) {
        if (body == null || body.isBlank()) {
            throw new CollectException("VWorld returned an empty response.");
        }
        if (body.stripLeading().startsWith("<")) {
            throw new CollectException("VWorld error (XML): " + CollectException.abbreviate(body));
        }
        VworldResponse response = responseReader.readValue(body);
        VworldResponse.Response r = response.response();
        if (r == null || r.status() == null) {
            throw new CollectException("Unexpected VWorld response: " + CollectException.abbreviate(body));
        }
        switch (r.status()) {
            case "OK" -> {
                long total = (r.record() == null || r.record().total() == null) ? 0 : Long.parseLong(r.record().total());
                List<VworldItem> items = (r.result() == null || r.result().items() == null) ? List.of() : r.result().items();
                return new VworldPage(total, items);
            }
            case "NOT_FOUND" -> {
                return new VworldPage(0, List.of());
            }
            default -> {
                String detail = r.error() == null ? "" : r.error().code() + " " + r.error().text();
                throw new CollectException("VWorld error: " + r.status() + " " + detail);
            }
        }
    }
}
