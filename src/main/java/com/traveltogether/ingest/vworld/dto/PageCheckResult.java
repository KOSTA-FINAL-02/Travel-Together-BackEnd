package com.traveltogether.ingest.vworld.dto;

/**
 * Result of requesting one page, to check whether later pages are served. Nothing is saved.
 *
 * @param received items on this page
 * @param firstId  id of the first item (compare with page 1 to spot a repeated page)
 * @param lastId   id of the last item
 * @param error    error message, null on success
 */
public record PageCheckResult(
        int page,
        long totalCount,
        int received,
        String firstId,
        String lastId,
        String error
) {
}
