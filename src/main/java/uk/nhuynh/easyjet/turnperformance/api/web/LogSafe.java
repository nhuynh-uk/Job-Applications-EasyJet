package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

/**
 * Makes client-controlled request values safe to write to a log line or echo in a problem
 * document. Control characters are replaced so a value cannot start a forged log line, and long
 * values are truncated so a request cannot flood the logs.
 */
public final class LogSafe {

	private static final int MAX_LENGTH = 200;

	private LogSafe() {
	}

	/** The value with control characters replaced by {@code ?}, truncated to 200 characters plus "...". */
	public static String printable(String value) {
		String cleaned = value.replaceAll("\\p{Cntrl}", "?");
		return cleaned.length() > MAX_LENGTH ? cleaned.substring(0, MAX_LENGTH) + "..." : cleaned;
	}
}
