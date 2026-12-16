package com.traveltogether.ingest.common;

import com.traveltogether.global.exception.CustomException;
import com.traveltogether.global.exception.ErrorCode;

/**
 * Thrown when an external API returns an error or a response that cannot be parsed.
 * The error code is EXTERNAL_API_ERROR; the detail message is kept so it can be stored in collect_progress.last_error.
 */
public class CollectException extends CustomException {

	private final String detail;

	public CollectException(String detail) {
		super(ErrorCode.EXTERNAL_API_ERROR);
		this.detail = detail;
	}

	@Override
	public String getMessage() {
		return detail;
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
