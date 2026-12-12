package com.traveltogether.ingest.common;

/**
 * Result of one collect call (one content type or one category code).
 *
 * @param target     what was requested (contentTypeId or category code)
 * @param totalCount total count the API reports for this target
 * @param received   items received in this call
 * @param saved      rows inserted or updated
 * @param error      error message, null when successful
 */
public record CollectResult(String target, long totalCount, int received, int saved, String error) {

    public static CollectResult success(String target, long totalCount, int received, int saved) {
        return new CollectResult(target, totalCount, received, saved, null);
    }

    public static CollectResult failure(String target, String error) {
        return new CollectResult(target, 0, 0, 0, error);
    }
}
