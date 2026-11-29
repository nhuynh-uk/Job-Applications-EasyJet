package uk.nhuynh.easyjet.turnperformance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Behaviour added when hardening the API after the production review. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiHardeningIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void repeatedFromParameterIs400ProblemInsteadOfSilentlyUsingTheFirst() throws Exception {
		mockMvc.perform(get("/api/airports/performance")
				.param("from", "2026-08-03", "2026-09-01").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("Parameter 'from' must be given only once."));
	}

	@Test
	void repeatedParameterIsRejectedOnTheAirportEndpointToo() throws Exception {
		mockMvc.perform(get("/api/airports/LGW/performance")
				.param("from", "2026-08-03").param("to", "2026-08-09", "2026-08-10"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Parameter 'to' must be given only once."));
	}

	@Test
	void repeatedUnknownParameterNameIsSanitisedInTheMessage() throws Exception {
		mockMvc.perform(get("/api/airports/slas").param("a".repeat(100), "1", "2"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Parameter '" + "a".repeat(32) + "...' must be given only once."));
	}

	@Test
	void unknownSingleParametersAreStillIgnored() throws Exception {
		mockMvc.perform(get("/api/airports/slas").param("verbose", "1")).andExpect(status().isOk());
	}

	@Test
	void aRangeOfExactlyTheMaximumLengthIsAccepted() throws Exception {
		// 2026-01-01 .. 2026-12-31 is 365 days; 2024 is a leap year: 2024-01-01 .. 2024-12-31 is 366 days.
		mockMvc.perform(get("/api/airports/performance").param("from", "2024-01-01").param("to", "2024-12-31"))
			.andExpect(status().isOk());
	}

	@Test
	void aRangeOneDayLongerThanTheMaximumIs400() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("from", "2024-01-01").param("to", "2025-01-01"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("The date range must not exceed 366 days"));
	}

	@Test
	void anAbsurdRangeIs400RatherThanDoingWork() throws Exception {
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "0001-01-01").param("to", "9999-12-31"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("The date range must not exceed 366 days"));
	}

	@Test
	void unknownRouteGetsAGenericProblemWithoutFrameworkWording() throws Exception {
		mockMvc.perform(get("/api/airports/slas/"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("No endpoint matches this path."));
	}

	@Test
	void apiResponsesAreRevalidatedAndCarryAnEtag() throws Exception {
		mockMvc.perform(get("/api/airports/slas"))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-cache"))
			.andExpect(header().exists(HttpHeaders.ETAG));
	}

	@Test
	void aConditionalRequestWithTheCurrentEtagGets304() throws Exception {
		String etag = mockMvc.perform(get("/api/airports/performance")
				.param("from", "2026-08-03").param("to", "2026-08-09"))
			.andReturn().getResponse().getHeader(HttpHeaders.ETAG);
		assertThat(etag).isNotBlank();

		mockMvc.perform(get("/api/airports/performance")
				.param("from", "2026-08-03").param("to", "2026-08-09")
				.header(HttpHeaders.IF_NONE_MATCH, etag))
			.andExpect(status().isNotModified());
	}

	@Test
	void errorResponsesAreNotGivenAnEtag() throws Exception {
		mockMvc.perform(get("/api/airports/XXX/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isNotFound())
			.andExpect(header().doesNotExist(HttpHeaders.ETAG));
	}
}
