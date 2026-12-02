package uk.nhuynh.easyjet.turnperformance.api.error;

import module java.base;

import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Replaces Spring Boot's default {@code /error} handler, which answers errors raised outside
 * Spring MVC (for example a {@code TRACE} request rejected by the container) with its own
 * JSON shape. Every such error now leaves as a generic problem document. A direct request
 * to {@code /error} is treated as an unknown path.
 */
@RestController
public class ProblemErrorController implements ErrorController {

	@RequestMapping("/error")
	public ResponseEntity<ProblemDetail> error(HttpServletRequest request) {
		Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
		HttpStatus status = code instanceof Integer value && HttpStatus.resolve(value) != null
			&& value >= 400
			? HttpStatus.valueOf(value)
			: HttpStatus.NOT_FOUND;
		String detail = status == HttpStatus.NOT_FOUND && code == null
			? "No endpoint matches this path."
			: "The request could not be processed.";
		return ResponseEntity.status(status)
			.contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.body(ProblemDetail.forStatusAndDetail(status, detail));
	}
}
