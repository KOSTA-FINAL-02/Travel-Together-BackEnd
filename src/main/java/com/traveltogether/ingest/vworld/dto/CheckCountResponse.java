package com.traveltogether.ingest.vworld.dto;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Item counts of the category codes marked 저장 in the classification CSV. Nothing is saved.
 *
 * @param codes         count per code
 * @param byAppCategory code count and item count summed per app category
 * @param total         item count summed over all codes
 */
public record CheckCountResponse(
		List<CodeCount> codes,
		@JsonProperty("by_app_category") Map<String, CategorySum> byAppCategory,
		long total
) {

	/**
	 * @param detail      세분류 name
	 * @param appCategory app category (관광지, 음식점, ...)
	 * @param error       error message, null on success
	 */
	public record CodeCount(
			String code,
			String detail,
			@JsonProperty("app_category") String appCategory,
			@JsonProperty("total_count") long totalCount,
			String error
	) {
	}

	public record CategorySum(
			@JsonProperty("code_count") int codeCount,
			@JsonProperty("total_count") long totalCount
	) {
	}
}
