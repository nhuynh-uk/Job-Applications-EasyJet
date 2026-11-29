package uk.nhuynh.easyjet.turnperformance.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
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

@SpringBootTest(properties = "app.rate-limit.requests-per-minute=2")
@AutoConfigureMockMvc
class RateLimitIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void exceedingTheLimitIs429ProblemWithRetryAfterReadableByTheBrowser() throws Exception {
		for (int i = 0; i < 4; i++) {
			mockMvc.perform(options("/api/airports/slas")
					.header(HttpHeaders.ORIGIN, "http://localhost:5173")
					.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
				.andExpect(status().isOk());
		}
		mockMvc.perform(get("/api/airports/slas").with(r -> { r.setRemoteAddr("192.0.2.9"); return r; }))
			.andExpect(status().isOk());
		mockMvc.perform(get("/api/airports/slas").with(r -> { r.setRemoteAddr("192.0.2.9"); return r; }))
			.andExpect(status().isOk());

		mockMvc.perform(get("/api/airports/slas")
				.with(r -> { r.setRemoteAddr("192.0.2.9"); return r; })
				.header(HttpHeaders.ORIGIN, "http://localhost:5173"))
			.andExpect(status().isTooManyRequests())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().string(HttpHeaders.RETRY_AFTER, "30"))
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
			.andExpect(jsonPath("$.status").value(429))
			.andExpect(jsonPath("$.requestId").isNotEmpty());
	}

	@Test
	void healthChecksAreNotRateLimited() throws Exception {
		for (int i = 0; i < 5; i++) {
			mockMvc.perform(get("/actuator/health").with(r -> { r.setRemoteAddr("192.0.2.10"); return r; }))
				.andExpect(status().isOk());
		}
	}
}

/** Rate limiting can be switched off, for example when a gateway already enforces it. */
@SpringBootTest(properties = {"app.rate-limit.enabled=false", "app.rate-limit.requests-per-minute=1"})
@AutoConfigureMockMvc
class RateLimitDisabledIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void noLimitIsAppliedWhenDisabled() throws Exception {
		for (int i = 0; i < 5; i++) {
			mockMvc.perform(get("/api/airports/slas")).andExpect(status().isOk());
		}
	}
}
