package uk.nhuynh.easyjet.turnperformance.api.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import jakarta.servlet.RequestDispatcher;

class ProblemErrorControllerTest {

	private final ProblemErrorController controller = new ProblemErrorController();

	private HttpStatus statusFor(Object code) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/error");
		if (code != null) {
			request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, code);
		}
		return HttpStatus.valueOf(controller.error(request).getStatusCode().value());
	}

	@Test
	void usesTheForwardedErrorStatus() {
		assertThat(statusFor(405)).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
		assertThat(statusFor(500)).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
	}

	@Test
	void fallsBackTo404ForMissingNonErrorOrUnknownStatuses() {
		assertThat(statusFor(null)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(statusFor(200)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(statusFor(999)).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(statusFor("500")).isEqualTo(HttpStatus.NOT_FOUND);
	}
}
