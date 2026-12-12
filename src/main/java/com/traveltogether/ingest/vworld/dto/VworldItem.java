package com.traveltogether.ingest.vworld.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One place item of the VWorld search response. All values arrive as strings.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VworldItem(
        String id,
        String title,
        String category,
        Address address,
        Point point
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Address(String road, String parcel) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Point(String x, String y) {
    }
}
