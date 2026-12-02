package uk.nhuynh.easyjet.turnperformance.application;

import module java.base;

/**
 * Raised when an airport code has no SLA definition. Codes are case-sensitive.
 * The client-supplied code is echoed in the message, so it is truncated and stripped
 * of control characters first.
 */
public class AirportNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;
	private static final int MAX_ECHOED_LENGTH = 16;

	public AirportNotFoundException(String airportCode) {
		super("Unknown airport code '" + printable(airportCode) + "'");
	}

	private static String printable(String value) {
		String cleaned = value.replaceAll("\\p{Cntrl}", "?");
		return cleaned.length() > MAX_ECHOED_LENGTH ? cleaned.substring(0, MAX_ECHOED_LENGTH) + "..." : cleaned;
	}
}
