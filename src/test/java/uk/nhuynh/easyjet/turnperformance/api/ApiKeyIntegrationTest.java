package uk.nhuynh.easyjet.turnperformance.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;

import uk.nhuynh.easyjet.turnperformance.api.web.ApiKeyInterceptor;

@SpringBootTest(properties = "app.security.api-keys=first-key,second-key")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ApiKeyIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void missingKeyIs401ProblemWithChallenge() throws Exception {
		mockMvc.perform(get("/api/airports/slas"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "ApiKey header=\"X-API-Key\""))
			.andExpect(jsonPath("$.detail").value("A valid X-API-Key header is required."));
	}

	@Test
	void wrongKeyIs401(CapturedOutput output) throws Exception {
		mockMvc.perform(get("/api/airports/slas").header(ApiKeyInterceptor.HEADER, "guess"))
			.andExpect(status().isUnauthorized());
		assertThat(output.getOut()).doesNotContain("guess");
	}

	@Test
	void anyConfiguredKeyIsAccepted() throws Exception {
		mockMvc.perform(get("/api/airports/slas").header(ApiKeyInterceptor.HEADER, "first-key"))
			.andExpect(status().isOk());
		mockMvc.perform(get("/api/airports/slas").header(ApiKeyInterceptor.HEADER, "second-key"))
			.andExpect(status().isOk());
	}

	@Test
	void corsPreflightDoesNotNeedTheKey() throws Exception {
		mockMvc.perform(options("/api/airports/slas")
				.header(HttpHeaders.ORIGIN, "http://localhost:5173")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "X-API-Key"))
			.andExpect(status().isOk());
	}

	@Test
	void healthStaysOpenForProbes() throws Exception {
		mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	void metricsNeedTheKeyToo() throws Exception {
		mockMvc.perform(get("/actuator/metrics"))
			.andExpect(status().isUnauthorized())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "ApiKey header=\"X-API-Key\""))
			.andExpect(jsonPath("$.status").value(401))
			.andExpect(jsonPath("$.detail").value("A valid X-API-Key header is required."))
			.andExpect(jsonPath("$.requestId").isNotEmpty());
		mockMvc.perform(get("/actuator/metrics/turnperformance.turns")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/actuator/metrics").header(ApiKeyInterceptor.HEADER, "guess"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void metricsAreServedWithAValidKey() throws Exception {
		mockMvc.perform(get("/actuator/metrics/turnperformance.turns").header(ApiKeyInterceptor.HEADER, "first-key"))
			.andExpect(status().isOk());
	}

	@Test
	void theActuatorIndexNeedsTheKey() throws Exception {
		mockMvc.perform(get("/actuator")).andExpect(status().isUnauthorized());
	}
}
