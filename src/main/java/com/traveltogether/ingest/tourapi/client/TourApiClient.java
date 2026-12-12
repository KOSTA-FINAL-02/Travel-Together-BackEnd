package com.traveltogether.ingest.tourapi.client;

import com.traveltogether.ingest.tourapi.config.TourApiProperties;
import com.traveltogether.ingest.tourapi.dto.TourApiItem;
import com.traveltogether.ingest.tourapi.dto.TourApiPage;
import com.traveltogether.ingest.tourapi.dto.TourApiResponse;
import com.traveltogether.ingest.common.CollectException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * KTO TourAPI (KorService2) client. The developer account is limited to 1,000 calls a day,
 * so every call is logged.
 */
@Component
@EnableConfigurationProperties(TourApiProperties.class)
public class TourApiClient {

    private static final Logger log = LoggerFactory.getLogger(TourApiClient.class);
    private static final String SUCCESS_CODE = "0000";

    private final TourApiProperties properties;
    private final RestClient restClient;
    private final ObjectReader responseReader;

    public TourApiClient(TourApiProperties properties, RestClient.Builder restClientBuilder, JsonMapper jsonMapper) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
        this.responseReader = jsonMapper.readerFor(TourApiResponse.class)
                // one item may arrive as an object instead of an array; no items arrives as ""
                .with(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY,
                        DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT)
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    /** One page of areaBasedList2 (regional tourism info). */
    public TourApiPage areaBasedList(String contentTypeId, int pageNo, int numOfRows) {
        if (properties.serviceKey() == null || properties.serviceKey().isBlank()) {
            throw new CollectException("TOUR_API_SERVICE_KEY is not set. Check backend/.env.");
        }

        // The service key contains +, / and =, so pass it as a URI variable to encode it strictly.
        URI uri = UriComponentsBuilder.fromUriString(properties.baseUrl())
                .path("/areaBasedList2")
                .queryParam("serviceKey", "{serviceKey}")
                .queryParam("MobileOS", "{mobileOs}")
                .queryParam("MobileApp", "{mobileApp}")
                .queryParam("_type", "json")
                .queryParam("arrange", "{arrange}")
                .queryParam("contentTypeId", "{contentTypeId}")
                .queryParam("pageNo", pageNo)
                .queryParam("numOfRows", numOfRows)
                .encode()
                .buildAndExpand(Map.of(
                        "serviceKey", properties.serviceKey(),
                        "mobileOs", properties.mobileOs(),
                        "mobileApp", properties.mobileApp(),
                        "arrange", properties.arrange(),
                        "contentTypeId", contentTypeId))
                .toUri();

        log.info("TourAPI call: areaBasedList2 contentTypeId={} pageNo={} numOfRows={}", contentTypeId, pageNo, numOfRows);
        String body = restClient.get().uri(uri).retrieve().body(String.class);

        TourApiResponse.Body result = parse(body);
        List<TourApiItem> items = (result.items() == null || result.items().item() == null)
                ? List.of()
                : result.items().item();
        return new TourApiPage(result.pageNo(), result.numOfRows(), result.totalCount(), items);
    }

    private TourApiResponse.Body parse(String body) {
        if (body == null || body.isBlank()) {
            throw new CollectException("TourAPI returned an empty response.");
        }
        // Errors such as an invalid key come back as XML even with _type=json.
        if (body.stripLeading().startsWith("<")) {
            throw new CollectException("TourAPI error (XML): " + CollectException.abbreviate(body));
        }
        TourApiResponse response = responseReader.readValue(body);
        if (response.response() == null || response.response().header() == null) {
            throw new CollectException("Unexpected TourAPI response: " + CollectException.abbreviate(body));
        }
        TourApiResponse.Header header = response.response().header();
        if (!SUCCESS_CODE.equals(header.resultCode())) {
            throw new CollectException("TourAPI error: " + header.resultCode() + " " + header.resultMsg());
        }
        return response.response().body();
    }
}
