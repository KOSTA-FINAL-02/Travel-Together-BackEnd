package com.traveltogether.ingest.common;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Result of a full collect run for one target (content type / category code).
 *
 * @param totalCount total count the API reported
 * @param totalPages last page
 * @param nextPage   page to request next time
 * @param status     IN_PROGRESS, DONE or ERROR
 * @param calls      API calls made for this target in this run
 * @param saved      rows inserted or updated in this run
 * @param error      why the run stopped at this target, null otherwise
 */
public record CollectAllResponse(
		String target,
		@JsonProperty("total_count") Long totalCount,
		@JsonProperty("total_pages") Integer totalPages,
		@JsonProperty("next_page") int nextPage,
		String status,
		int calls,
		int saved,
		String error
) {
}
