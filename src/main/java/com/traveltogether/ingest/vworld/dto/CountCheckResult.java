package com.traveltogether.ingest.vworld.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * Item counts of the category codes marked 저장 in the classification CSV. Nothing is saved.
 *
 * @param codes         count per code
 * @param byAppCategory code count and item count summed per app category
 * @param total         item count summed over all codes
 */
public record CountCheckResult(
        List<CodeCount> codes,
        Map<String, CategorySum> byAppCategory,
        long total
) {

    /**
     * @param error error message, null on success
     */
    public record CodeCount(
            String code,
            @JsonProperty("세분류") String detail,
            @JsonProperty("앱카테고리") String appCategory,
            long totalCount,
            String error
    ) {
    }

    public record CategorySum(int codeCount, long totalCount) {
    }
}
