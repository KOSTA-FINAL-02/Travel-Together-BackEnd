package com.traveltogether.ingest.vworld.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Address API (getcoord) response: {"response": {"status": "OK", "result": {"point": {"x": "...", "y": "..."}}}}
 * status is OK, NOT_FOUND or ERROR.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VworldCoordResponse(Response response) {

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Response(String status, Result result, VworldResponse.Error error) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Result(Point point) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Point(String x, String y) {
	}
}
