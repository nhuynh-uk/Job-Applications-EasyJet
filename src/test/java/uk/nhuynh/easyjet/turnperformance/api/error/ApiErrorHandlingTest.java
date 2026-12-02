package uk.nhuynh.easyjet.turnperformance.api.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import uk.nhuynh.easyjet.turnperformance.api.AirportController;
import uk.nhuynh.easyjet.turnperformance.application.AirportNotFoundException;
import uk.nhuynh.easyjet.turnperformance.application.TurnPerformanceService;
import uk.nhuynh.easyjet.turnperformance.domain.performance.InvalidDateRangeException;

/** Story 10: every error is an RFC 9457 problem document that never leaks internals. */
@WebMvcTest(AirportController.class)
@ExtendWith(OutputCaptureExtension.class)
class ApiErrorHandlingTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TurnPerformanceService service;

	@Test
	void missingFromIs400ProblemNamingTheParameter() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.title").value("Bad Request"))
			.andExpect(jsonPath("$.detail").value("Required parameter 'from' is missing."));
	}

	@Test
	void missingToIs400ProblemNamingTheParameter() throws Exception {
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-08-03"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Required parameter 'to' is missing."));
	}

	@Test
	void malformedDateIs400ProblemWithoutJavaTypeNames() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("from", "03/08/2026").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("Parameter 'from' must be a valid date in YYYY-MM-DD format."))
			.andExpect(content().string(not(containsString("java.time"))))
			.andExpect(content().string(not(containsString("Failed to convert"))));
	}

	@Test
	void impossibleCalendarDateIs400() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-02-30").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Parameter 'from' must be a valid date in YYYY-MM-DD format."));
	}

	@Test
	void reversedRangeIs400ProblemExplainingTheRule() throws Exception {
		given(service.portfolioPerformance(any(), any()))
			.willThrow(InvalidDateRangeException.reversed(
				LocalDate.parse("2026-08-09"), LocalDate.parse("2026-08-03")));

		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-09").param("to", "2026-08-03"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("'from' (2026-08-09) must not be after 'to' (2026-08-03)"));
	}

	@Test
	void unknownAirportIs404Problem() throws Exception {
		given(service.airportPerformance(any(), any(), any())).willThrow(new AirportNotFoundException("XXX"));

		mockMvc.perform(get("/api/airports/XXX/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("Unknown airport code 'XXX'"));
	}

	@Test
	void unknownRouteIs404Problem() throws Exception {
		mockMvc.perform(get("/api/nothing-here"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(404));
	}

	@Test
	void unsupportedMethodIs405Problem() throws Exception {
		mockMvc.perform(post("/api/airports/slas"))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(405));
	}

	@Test
	void unexpectedFailureIs500WithGenericBodyAndIsLoggedServerSide(CapturedOutput output) throws Exception {
		given(service.airportSlas())
			.willThrow(new IllegalStateException("secret /var/data/internal-path.json db=hunter2"));

		MvcResult result = mockMvc.perform(get("/api/airports/slas"))
			.andExpect(status().isInternalServerError())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(500))
			.andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
			.andReturn();

		String body = result.getResponse().getContentAsString();
		assertThat(body)
			.doesNotContain("hunter2")
			.doesNotContain("internal-path")
			.doesNotContain("IllegalStateException")
			.doesNotContain("trace")
			.doesNotContain("at uk.nhuynh");
		assertThat(output.getAll())
			.contains("Unhandled exception")
			.contains("hunter2")
			.contains("IllegalStateException");
	}
}
