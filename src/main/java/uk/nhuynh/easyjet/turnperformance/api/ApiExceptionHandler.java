package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import uk.nhuynh.easyjet.turnperformance.service.AirportNotFoundException;
import uk.nhuynh.easyjet.turnperformance.service.InvalidDateRangeException;

/**
 * Maps domain errors to RFC 9457 problem details. Story 10 extends this to missing
 * and malformed parameters and adds CORS coverage.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(AirportNotFoundException.class)
	public ProblemDetail airportNotFound(AirportNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(InvalidDateRangeException.class)
	public ProblemDetail invalidDateRange(InvalidDateRangeException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}
}
