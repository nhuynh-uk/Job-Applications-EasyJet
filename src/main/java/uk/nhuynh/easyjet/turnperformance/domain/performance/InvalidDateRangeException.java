package uk.nhuynh.easyjet.turnperformance.domain.performance;

import module java.base;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Raised when a requested date range is missing, reversed or longer than allowed. The checks
 * live here so every caller (service and calculator) rejects a bad range the same way, which
 * the API maps to {@code 400}.
 */
public class InvalidDateRangeException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private InvalidDateRangeException(String message) {
		super(message);
	}

	/** @throws InvalidDateRangeException if either end is missing or {@code from} is after {@code to} */
	public static void requireOrdered(LocalDate from, LocalDate to) {
		if (from == null || to == null) {
			throw new InvalidDateRangeException("Both 'from' and 'to' are required");
		}
		if (from.isAfter(to)) {
			throw reversed(from, to);
		}
	}

	/** @throws InvalidDateRangeException as {@link #requireOrdered}, or if the range spans more than {@code maxDays} */
	public static void requireValid(LocalDate from, LocalDate to, int maxDays) {
		requireOrdered(from, to);
		if (ChronoUnit.DAYS.between(from, to) + 1 > maxDays) {
			throw tooLarge(maxDays);
		}
	}

	public static InvalidDateRangeException reversed(LocalDate from, LocalDate to) {
		return new InvalidDateRangeException("'from' (" + from + ") must not be after 'to' (" + to + ")");
	}

	public static InvalidDateRangeException tooLarge(int maxDays) {
		return new InvalidDateRangeException("The date range must not exceed " + maxDays + " days");
	}
}
