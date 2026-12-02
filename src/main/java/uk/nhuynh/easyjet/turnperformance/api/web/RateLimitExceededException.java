package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

/** Raised when a client exceeds its request rate; mapped to 429 with Retry-After. */
public class RateLimitExceededException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final long retryAfterSeconds;

	public RateLimitExceededException(long retryAfterSeconds) {
		super("Too many requests. Retry after " + retryAfterSeconds + " seconds.");
		this.retryAfterSeconds = retryAfterSeconds;
	}

	public long retryAfterSeconds() {
		return retryAfterSeconds;
	}
}
