package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

/** Raised when a query parameter is given more than once, which would be ambiguous. */
public class RepeatedParameterException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public RepeatedParameterException(String parameterName) {
		super("Parameter '" + parameterName + "' must be given only once.");
	}
}
