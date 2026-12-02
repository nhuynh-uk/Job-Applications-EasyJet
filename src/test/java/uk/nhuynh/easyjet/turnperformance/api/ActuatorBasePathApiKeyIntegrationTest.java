package uk.nhuynh.easyjet.turnperformance.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import uk.nhuynh.easyjet.turnperformance.api.web.ApiKeyInterceptor;

/** The key check must follow the actuator if its base path is moved, not stay on /actuator. */
@SpringBootTest(properties = {
	"app.security.api-keys=first-key",
	"management.endpoints.web.base-path=/ops"
})
@AutoConfigureMockMvc
class ActuatorBasePathApiKeyIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void metricsAtTheMovedPathNeedTheKey() throws Exception {
		mockMvc.perform(get("/ops/metrics"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().exists("WWW-Authenticate"));
		mockMvc.perform(get("/ops/metrics").header(ApiKeyInterceptor.HEADER, "first-key"))
			.andExpect(status().isOk());
	}

	@Test
	void healthAtTheMovedPathStaysOpen() throws Exception {
		mockMvc.perform(get("/ops/health")).andExpect(status().isOk());
	}
}
