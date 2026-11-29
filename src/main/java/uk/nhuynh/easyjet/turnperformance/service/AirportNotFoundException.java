package uk.nhuynh.easyjet.turnperformance.service;

import module java.base;

/** Raised when an airport code has no SLA definition. Codes are case-sensitive. */
public class AirportNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public AirportNotFoundException(String airportCode) {
		super("Unknown airport code '" + airportCode + "'");
	}
}
