package com.traveltogether.ingest.progress;

/**
 * One row of collect_progress: how far a source/target has been collected.
 *
 * @param nextPage   page to request next
 * @param totalCount total count the API reported (null before the first call)
 * @param totalPages last page (null before the first call)
 * @param status     IN_PROGRESS, DONE or ERROR
 */
public record CollectProgress(
        String source,
        String target,
        int nextPage,
        Long totalCount,
        Integer totalPages,
        String status,
        String lastError
) {

    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String DONE = "DONE";
    public static final String ERROR = "ERROR";

    public boolean isDone() {
        return DONE.equals(status);
    }
}
