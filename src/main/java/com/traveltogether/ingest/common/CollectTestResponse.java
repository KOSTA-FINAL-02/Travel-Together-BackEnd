package com.traveltogether.ingest.common;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Result of one collect call (one content type or one category code).
 *
 * @param target     what was requested (contentTypeId or category code)
 * @param totalCount total count the API reports for this target
 * @param received   items received in this call
 * @param saved      rows inserted or updated
 * @param error      error message, null when successful
 */
public record CollectTestResponse(
		String target,
		@JsonProperty("total_count") long totalCount,
		int received,
		int saved,
		String error
) {

	public static CollectTestResponse success(String target, long totalCount, int received, int saved) {
		return new CollectTestResponse(target, totalCount, received, saved, null);
	}

	public static CollectTestResponse failure(String target, String error) {
		return new CollectTestResponse(target, 0, 0, 0, error);
	}
}
