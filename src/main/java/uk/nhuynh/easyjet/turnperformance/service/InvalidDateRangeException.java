package uk.nhuynh.easyjet.turnperformance.service;

import module java.base;

import java.time.LocalDate;

/** Raised when the requested date range is reversed or longer than allowed. */
public class InvalidDateRangeException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private InvalidDateRangeException(String message) {
		super(message);
	}

	public static InvalidDateRangeException reversed(LocalDate from, LocalDate to) {
		return new InvalidDateRangeException("'from' (" + from + ") must not be after 'to' (" + to + ")");
	}

	public static InvalidDateRangeException tooLarge(int maxDays) {
		return new InvalidDateRangeException("The date range must not exceed " + maxDays + " days");
	}
}
