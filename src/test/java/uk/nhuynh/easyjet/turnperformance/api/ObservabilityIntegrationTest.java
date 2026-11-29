package uk.nhuynh.easyjet.turnperformance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Correlation ids, access logging, consistent problem shape and data-quality metrics. */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ObservabilityIntegrationTest {

	private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

	@Autowired
	private MockMvc mockMvc;

	@Test
	void everyResponseCarriesAGeneratedRequestId() throws Exception {
		mockMvc.perform(get("/api/airports/slas"))
			.andExpect(status().isOk())
			.andExpect(header().string(RequestIdFilter.HEADER, matchesPattern(UUID_PATTERN)));
	}

	@Test
	void aSafeIncomingRequestIdIsReusedSoAGatewayIdFlowsThrough() throws Exception {
		mockMvc.perform(get("/api/airports/slas").header(RequestIdFilter.HEADER, "gw-123.abc_DEF"))
			.andExpect(header().string(RequestIdFilter.HEADER, "gw-123.abc_DEF"));
	}

	@Test
	void anUnsafeIncomingRequestIdIsReplaced() throws Exception {
		mockMvc.perform(get("/api/airports/slas").header(RequestIdFilter.HEADER, "bad id\r\ninjected"))
			.andExpect(header().string(RequestIdFilter.HEADER, matchesPattern(UUID_PATTERN)));
		mockMvc.perform(get("/api/airports/slas").header(RequestIdFilter.HEADER, "x".repeat(65)))
			.andExpect(header().string(RequestIdFilter.HEADER, matchesPattern(UUID_PATTERN)));
	}

	@Test
	void problemDocumentsCarryInstanceAndTheSameRequestId() throws Exception {
		MvcResult result = mockMvc.perform(get("/api/airports/XXX/performance")
				.param("from", "2026-08-03").param("to", "2026-08-09")
				.header(RequestIdFilter.HEADER, "trace-42"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.instance").value("/api/airports/XXX/performance"))
			.andExpect(jsonPath("$.requestId").value("trace-42"))
			.andReturn();

		assertThat(result.getResponse().getHeader(RequestIdFilter.HEADER)).isEqualTo("trace-42");
	}

	@Test
	void instanceIsAValidUriEvenForAnUnusualPath() throws Exception {
		mockMvc.perform(get("/api/airports/{code}/performance", "A B\"<")
				.param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.instance").value("/api/airports/A%20B%22%3C/performance"));
	}

	@Test
	void encodePathKeepsValidEscapesAndEncodesTheRest() {
		assertThat(ProblemDetailEnricher.encodePath("/a%20b")).isEqualTo("/a%20b");
		assertThat(ProblemDetailEnricher.encodePath("/a b")).isEqualTo("/a%20b");
		assertThat(ProblemDetailEnricher.encodePath("/100%")).isEqualTo("/100%25");
		assertThat(ProblemDetailEnricher.encodePath("/%zz")).isEqualTo("/%25zz");
		assertThat(ProblemDetailEnricher.encodePath("/caf\u00e9")).isEqualTo("/caf%C3%A9");
		assertThat(ProblemDetailEnricher.encodePath("/a?b#c")).isEqualTo("/a%3Fb%23c");
	}

	@Test
	void frameworkProblemsGetTheSameShape() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.instance").value("/api/airports/performance"))
			.andExpect(jsonPath("$.requestId").isNotEmpty());
	}

	@Test
	void successBodiesAreNotChanged() throws Exception {
		mockMvc.perform(get("/api/airports/slas"))
			.andExpect(jsonPath("$[0].requestId").doesNotExist())
			.andExpect(jsonPath("$[0].instance").doesNotExist());
	}

	@Test
	void eachRequestWritesOneAccessLogLineWithItsRequestId(CapturedOutput output) throws Exception {
		mockMvc.perform(get("/api/airports/slas").header(RequestIdFilter.HEADER, "access-77"));

		assertThat(output.getOut()).containsPattern("\\[access-77\\].*GET /api/airports/slas -> 200 in \\d+ ms");
	}

	@Test
	void accessLogNeutralisesControlCharactersInTheRequest(CapturedOutput output) throws Exception {
		mockMvc.perform(get("/api/airports/slas").queryParam("x", "a\nFAKE LOG LINE"));

		// The raw (still percent-encoded) query is logged, so a newline cannot start a forged line.
		assertThat(output.getOut()).doesNotContain("\nFAKE LOG LINE").contains("x=a%0AFAKE%20LOG%20LINE");
	}

	@Test
	void printableStripsControlCharactersAndCapsLength() {
		assertThat(RequestIdFilter.printable("a\r\nb\tc")).isEqualTo("a??b?c");
		assertThat(RequestIdFilter.printable("x".repeat(500))).hasSize(203).endsWith("...");
	}

	@Test
	void directRequestToTheErrorPathIsA404Problem() throws Exception {
		mockMvc.perform(get("/error"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("No endpoint matches this path."))
			.andExpect(jsonPath("$.timestamp").doesNotExist());
	}

	@Test
	void forwardedErrorUsesTheOriginalStatusAndPath() throws Exception {
		mockMvc.perform(get("/error")
				.requestAttr(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE, 405)
				.requestAttr(jakarta.servlet.RequestDispatcher.ERROR_REQUEST_URI, "/api/airports/slas"))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(jsonPath("$.status").value(405))
			.andExpect(jsonPath("$.instance").value("/api/airports/slas"))
			.andExpect(jsonPath("$.detail").value("The request could not be processed."));
	}

	@Test
	void dataQualityMetricsArePublished() throws Exception {
		mockMvc.perform(get("/actuator/metrics/turnperformance.events.collapsed.duplicates"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.measurements[0].value").value(15.0));
		mockMvc.perform(get("/actuator/metrics/turnperformance.events.raw"))
			.andExpect(jsonPath("$.measurements[0].value").value(1415.0));
		mockMvc.perform(get("/actuator/metrics/turnperformance.events.unique"))
			.andExpect(jsonPath("$.measurements[0].value").value(1400.0));
		mockMvc.perform(get("/actuator/metrics/turnperformance.turns"))
			.andExpect(jsonPath("$.measurements[0].value").value(140.0));
	}

	@Test
	void sensitiveActuatorEndpointsStayClosed() throws Exception {
		mockMvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
		mockMvc.perform(get("/actuator/configprops")).andExpect(status().isNotFound());
	}
}
