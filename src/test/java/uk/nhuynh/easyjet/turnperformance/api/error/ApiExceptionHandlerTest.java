package uk.nhuynh.easyjet.turnperformance.api.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.LocalDate;

import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.TypeMismatchException;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

@ExtendWith(OutputCaptureExtension.class)
class ApiExceptionHandlerTest {

	private final TestableHandler handler = new TestableHandler();
	private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/airports/slas");

	/** Exposes the protected override for direct testing. */
	private static final class TestableHandler extends ApiExceptionHandler {
		ResponseEntity<Object> typeMismatch(TypeMismatchException exception, MockHttpServletRequest request) {
			return handleTypeMismatch(exception, new HttpHeaders(), HttpStatus.BAD_REQUEST, new ServletWebRequest(request));
		}
	}

	private static TypeMismatchException mismatch(String property, Class<?> requiredType) {
		TypeMismatchException exception = new TypeMismatchException("bad", requiredType);
		exception.initPropertyName(property);
		return exception;
	}

	@Test
	void dateParameterMismatchExplainsTheDateFormat() {
		ProblemDetail problem = (ProblemDetail) handler.typeMismatch(mismatch("from", LocalDate.class), request).getBody();

		assertThat(problem.getDetail()).isEqualTo("Parameter 'from' must be a valid date in YYYY-MM-DD format.");
	}

	@Test
	void nonDateParameterMismatchDoesNotClaimToBeADate() {
		ProblemDetail problem = (ProblemDetail) handler.typeMismatch(mismatch("page", Integer.class), request).getBody();

		assertThat(problem.getDetail()).isEqualTo("Parameter 'page' must be a valid value.");
	}

	@Test
	void clientDisconnectIsNotLoggedAsAnError(CapturedOutput output) {
		assertThatCode(() -> handler.clientAborted(new ClientAbortException("Broken pipe"), request))
			.doesNotThrowAnyException();

		assertThat(output.getOut()).doesNotContain("ERROR");
	}

	@Test
	void unexpectedErrorLogsMethodAndPathButReturnsGenericBody(CapturedOutput output) {
		ProblemDetail problem = handler.unexpected(new IllegalStateException("db password=hunter2"), request);

		assertThat(problem.getStatus()).isEqualTo(500);
		assertThat(problem.getDetail()).isEqualTo("An unexpected error occurred.");
		assertThat(output.getOut()).contains("Unhandled exception during GET /api/airports/slas").contains("hunter2");
	}
}
