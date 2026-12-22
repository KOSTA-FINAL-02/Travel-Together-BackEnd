package com.traveltogether.ingest.transform;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Result of one place transform run.
 *
 * @param tourApi      TourAPI rows inserted or updated in place
 * @param vworld       VWorld rows inserted or updated in place
 * @param vworldCodes  VWorld category codes transformed (codes excluded by app category or group are left out)
 * @param regionMatched   places with a region_id after the run
 * @param regionUnmatched places left with no region_id (only those another table points at; the rest are deleted)
 * @param regionDeleted   places deleted because no region could be found (North Korea coordinates with no address, etc.)
 * @param reportFile      CSV of the places that need a look (NEAR_BOUNDARY, NO_REGION, MISMATCH, with the fix)
 */
public record PlaceTransformResponse(
		@JsonProperty("tour_api") int tourApi,
		int vworld,
		@JsonProperty("vworld_codes") int vworldCodes,
		@JsonProperty("region_matched") long regionMatched,
		@JsonProperty("region_unmatched") long regionUnmatched,
		@JsonProperty("region_deleted") long regionDeleted,
		@JsonProperty("report_file") String reportFile
) {
}
