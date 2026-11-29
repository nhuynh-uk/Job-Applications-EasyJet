package uk.nhuynh.easyjet.turnperformance.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

/** Story 10: the supplied React dev origin can call the API; other origins cannot. */
@SpringBootTest
@AutoConfigureMockMvc
class CorsIntegrationTest {

	private static final String REACT_ORIGIN = "http://localhost:5173";

	@Autowired
	private MockMvc mockMvc;

	@Test
	void preflightFromReactOriginIsAllowed() throws Exception {
		mockMvc.perform(options("/api/airports/performance")
				.header(HttpHeaders.ORIGIN, REACT_ORIGIN)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, REACT_ORIGIN))
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,OPTIONS"));
	}

	@Test
	void preflightFromUnknownOriginIsRejected() throws Exception {
		mockMvc.perform(options("/api/airports/performance")
				.header(HttpHeaders.ORIGIN, "http://evil.example")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	@Test
	void preflightForDisallowedMethodIsRejected() throws Exception {
		mockMvc.perform(options("/api/airports/slas")
				.header(HttpHeaders.ORIGIN, REACT_ORIGIN)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE"))
			.andExpect(status().isForbidden());
	}

	@Test
	void actualRequestFromReactOriginCarriesAllowOriginHeader() throws Exception {
		mockMvc.perform(get("/api/airports/slas").header(HttpHeaders.ORIGIN, REACT_ORIGIN))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, REACT_ORIGIN));
	}

	@Test
	void errorResponsesAreAlsoReadableByTheBrowser() throws Exception {
		mockMvc.perform(get("/api/airports/XXX/performance")
				.param("from", "2026-08-03").param("to", "2026-08-09")
				.header(HttpHeaders.ORIGIN, REACT_ORIGIN))
			.andExpect(status().isNotFound())
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, REACT_ORIGIN));
		mockMvc.perform(get("/api/airports/performance")
				.param("from", "bad").param("to", "2026-08-09")
				.header(HttpHeaders.ORIGIN, REACT_ORIGIN))
			.andExpect(status().isBadRequest())
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, REACT_ORIGIN));
	}

	@Test
	void requestFromUnknownOriginGetsNoAllowOriginHeader() throws Exception {
		mockMvc.perform(get("/api/airports/slas").header(HttpHeaders.ORIGIN, "http://evil.example"))
			.andExpect(status().isForbidden());
	}
}
