package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

/** Raised when API keys are configured and the request has no valid X-API-Key; mapped to 401. */
public class ApiKeyRequiredException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public static final String MESSAGE = "A valid X-API-Key header is required.";

	public ApiKeyRequiredException() {
		super(MESSAGE);
	}
}
