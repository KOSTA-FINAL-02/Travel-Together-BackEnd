package com.traveltogether.ingest.vworld.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Whole search response: {"response": {"status": "OK", "record": {...}, "result": {"items": [...]}}}
 * status is OK, NOT_FOUND or ERROR.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record VworldResponse(Response response) {

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Response(String status, Record record, Result result, Error error) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Record(String total, String current) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Result(List<VworldItem> items) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Error(String level, String code, String text) {
	}
}
