package uk.nhuynh.easyjet.turnperformance.api.error;

import module java.base;

import java.time.LocalDate;

import org.apache.catalina.connector.ClientAbortException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;
import uk.nhuynh.easyjet.turnperformance.api.web.ApiKeyInterceptor;
import uk.nhuynh.easyjet.turnperformance.api.web.ApiKeyRequiredException;
import uk.nhuynh.easyjet.turnperformance.api.web.LogSafe;
import uk.nhuynh.easyjet.turnperformance.api.web.RateLimitExceededException;
import uk.nhuynh.easyjet.turnperformance.api.web.RepeatedParameterException;
import uk.nhuynh.easyjet.turnperformance.application.AirportNotFoundException;
import uk.nhuynh.easyjet.turnperformance.domain.performance.InvalidDateRangeException;

/**
 * Every error leaves the API as an RFC 9457 problem document. Framework errors
 * (missing or malformed parameters, unknown routes, wrong methods) are handled by
 * {@link ResponseEntityExceptionHandler}; the overrides below replace messages that
 * would expose Java type names. Unexpected failures are logged in full here and
 * returned as a generic 500, so no stack trace, path or exception text reaches a client.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(AirportNotFoundException.class)
	public ProblemDetail airportNotFound(AirportNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(InvalidDateRangeException.class)
	public ProblemDetail invalidDateRange(InvalidDateRangeException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	@ExceptionHandler(RateLimitExceededException.class)
	public ResponseEntity<ProblemDetail> rateLimited(RateLimitExceededException exception) {
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
			.header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
			.body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage()));
	}

	@ExceptionHandler(ApiKeyRequiredException.class)
	public ResponseEntity<ProblemDetail> unauthenticated(ApiKeyRequiredException exception) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
			.header(HttpHeaders.WWW_AUTHENTICATE, "ApiKey header=\"" + ApiKeyInterceptor.HEADER + "\"")
			.body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage()));
	}

	@ExceptionHandler(RepeatedParameterException.class)
	public ProblemDetail repeatedParameter(RepeatedParameterException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	/**
	 * The client went away while the response was being written. There is nobody to answer
	 * and nothing wrong with the service, so this is not an error. (Spring already handles
	 * the wrapped form, {@code AsyncRequestNotUsableException}, in the base class.)
	 */
	@ExceptionHandler(ClientAbortException.class)
	public void clientAborted(ClientAbortException exception, HttpServletRequest request) {
		log.debug("Client disconnected during {} {}: {}", request.getMethod(),
			LogSafe.printable(request.getRequestURI()), exception.getMessage());
	}

	@ExceptionHandler(Exception.class)
	public ProblemDetail unexpected(Exception exception, HttpServletRequest request) {
		// The requestId is in the MDC, so this line can be matched to the access log and the client's report.
		log.error("Unhandled exception during {} {}", request.getMethod(),
			LogSafe.printable(request.getRequestURI()), exception);
		return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
	}

	@Override
	protected ResponseEntity<Object> handleNoResourceFoundException(
		NoResourceFoundException exception,
		HttpHeaders headers,
		HttpStatusCode status,
		WebRequest request
	) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No endpoint matches this path.");
		return handleExceptionInternal(exception, problem, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleMissingServletRequestParameter(
		MissingServletRequestParameterException exception,
		HttpHeaders headers,
		HttpStatusCode status,
		WebRequest request
	) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
			HttpStatus.BAD_REQUEST, "Required parameter '" + exception.getParameterName() + "' is missing.");
		return handleExceptionInternal(exception, problem, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleTypeMismatch(
		TypeMismatchException exception,
		HttpHeaders headers,
		HttpStatusCode status,
		WebRequest request
	) {
		String expected = LocalDate.class.equals(exception.getRequiredType())
			? "a valid date in YYYY-MM-DD format"
			: "a valid value";
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
			HttpStatus.BAD_REQUEST, "Parameter '" + exception.getPropertyName() + "' must be " + expected + ".");
		return handleExceptionInternal(exception, problem, headers, status, request);
	}
}
