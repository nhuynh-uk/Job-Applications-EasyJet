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

/** The allowed origin list is configurable through app.cors.allowed-origins. */
@SpringBootTest(properties = "app.cors.allowed-origins=https://dashboard.example.com,http://localhost:3000")
@AutoConfigureMockMvc
class ConfiguredCorsOriginsTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void configuredOriginsReplaceTheDefault() throws Exception {
		for (String origin : new String[] {"https://dashboard.example.com", "http://localhost:3000"}) {
			mockMvc.perform(options("/api/airports/slas")
					.header(HttpHeaders.ORIGIN, origin)
					.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin));
		}
		mockMvc.perform(options("/api/airports/slas")
				.header(HttpHeaders.ORIGIN, "http://localhost:5173")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
			.andExpect(status().isForbidden());
	}
}
