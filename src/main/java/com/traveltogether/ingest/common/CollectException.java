package com.traveltogether.ingest.common;

/**
 * Thrown when an external API returns an error or a response that cannot be parsed.
 */
public class CollectException extends RuntimeException {

    public CollectException(String message) {
        super(message);
    }

    /** Shortens a response body for error messages. */
    public static String abbreviate(String body) {
        if (body == null) {
            return "";
        }
        String oneLine = body.replaceAll("\\s+", " ").strip();
        return oneLine.length() > 300 ? oneLine.substring(0, 300) + "..." : oneLine;
    }
}
