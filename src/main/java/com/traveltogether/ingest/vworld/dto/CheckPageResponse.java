package com.traveltogether.ingest.vworld.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Result of requesting one page, to check whether later pages are served. Nothing is saved.
 *
 * @param received items on this page
 * @param firstId  id of the first item (compare with page 1 to spot a repeated page)
 * @param lastId   id of the last item
 * @param error    error message, null on success
 */
public record CheckPageResponse(
		int page,
		@JsonProperty("total_count") long totalCount,
		int received,
		@JsonProperty("first_id") String firstId,
		@JsonProperty("last_id") String lastId,
		String error
) {
}
