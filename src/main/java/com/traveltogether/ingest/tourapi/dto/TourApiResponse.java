package com.traveltogether.ingest.tourapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Whole list response: {"response": {"header": {...}, "body": {...}}}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TourApiResponse(Response response) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Response(Header header, Body body) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Header(String resultCode, String resultMsg) {
    }

    /** When there are no results, items arrives as "" and becomes null. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Body(Items items, int numOfRows, int pageNo, long totalCount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Items(List<TourApiItem> item) {
    }
}
