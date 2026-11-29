package uk.nhuynh.easyjet.turnperformance.service;

import module java.base;

import java.time.LocalDate;

/** Raised when the requested range ends before it starts. */
public class InvalidDateRangeException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public InvalidDateRangeException(LocalDate from, LocalDate to) {
		super("'from' (" + from + ") must not be after 'to' (" + to + ")");
	}
}
