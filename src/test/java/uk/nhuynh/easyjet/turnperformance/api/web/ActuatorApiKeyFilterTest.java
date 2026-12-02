package uk.nhuynh.easyjet.turnperformance.api.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ActuatorApiKeyFilterTest {

	private final ActuatorApiKeyFilter filter = new ActuatorApiKeyFilter(new ApiKeyInterceptor(List.of("good-key")), "/actuator");

	private MockHttpServletResponse call(String uri, String key) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
		if (key != null) {
			request.addHeader(ApiKeyInterceptor.HEADER, key);
		}
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, new MockFilterChain());
		return response;
	}

	@Test
	void refusesMetricsWithoutAKeyWithAChallenge() throws Exception {
		MockHttpServletResponse response = call("/actuator/metrics", null);

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getHeader("WWW-Authenticate")).isEqualTo(ApiKeyInterceptor.CHALLENGE);
		assertThat(response.getContentType()).startsWith("application/problem+json");
		assertThat(response.getContentAsString())
			.contains("\"status\":401")
			.contains("A valid X-API-Key header is required.")
			.doesNotContain("requestId");
	}

	@Test
	void includesTheRequestIdWhenOneWasAssigned() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/metrics");
		request.setAttribute(RequestIdFilter.ATTRIBUTE, "abc-123");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(request, response, new MockFilterChain());

		assertThat(response.getContentAsString()).contains("\"requestId\":\"abc-123\"");
	}

	@Test
	void passesARequestWithAValidKeyOn() throws Exception {
		assertThat(call("/actuator/metrics", "good-key").getStatus()).isEqualTo(200);
	}

	@Test
	void leavesOnlyHealthOpen() throws Exception {
		assertThat(call("/actuator/health", null).getStatus()).isEqualTo(200);
		assertThat(call("/actuator/health/liveness", null).getStatus()).isEqualTo(200);
		assertThat(call("/actuator/healthz", null).getStatus()).isEqualTo(401);
		assertThat(call("/actuator/health-extra", null).getStatus()).isEqualTo(401);
	}

	@Test
	void anEncodedOrDecoratedSpellingOfAProtectedPathIsStillProtected() throws Exception {
		assertThat(call("/%61ctuator/metrics", null).getStatus()).isEqualTo(401);
		assertThat(call("/actuator/metrics;jsessionid=x", null).getStatus()).isEqualTo(401);
		assertThat(call("/actuator//metrics", null).getStatus()).isEqualTo(401);
		assertThat(call("/actuator/metrics/", null).getStatus()).isEqualTo(401);
	}

	@Test
	void doesNothingWhenNoKeysAreConfigured() throws Exception {
		ActuatorApiKeyFilter open = new ActuatorApiKeyFilter(new ApiKeyInterceptor(List.of()), "/actuator");
		MockHttpServletResponse response = new MockHttpServletResponse();

		open.doFilter(new MockHttpServletRequest("GET", "/actuator/metrics"), response, new MockFilterChain());

		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void aCorsPreflightNeedsNoKey() throws Exception {
		MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", "/actuator/metrics");
		preflight.addHeader("Origin", "http://localhost:5173");
		preflight.addHeader("Access-Control-Request-Method", "GET");
		MockHttpServletResponse response = new MockHttpServletResponse();

		filter.doFilter(preflight, response, new MockFilterChain());

		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void followsAMovedBasePathAndKeepsItsOwnHealthOpen() throws Exception {
		ActuatorApiKeyFilter moved = new ActuatorApiKeyFilter(new ApiKeyInterceptor(List.of("good-key")), "/ops");

		assertThat(statusFrom(moved, "/ops/metrics")).isEqualTo(401);
		assertThat(statusFrom(moved, "/ops/health")).isEqualTo(200);
		assertThat(statusFrom(moved, "/ops/health/liveness")).isEqualTo(200);
		assertThat(statusFrom(moved, "/ops/healthz")).isEqualTo(401);
	}

	@Test
	void anActuatorRootedAtSlashStillExemptsOnlyHealth() throws Exception {
		ActuatorApiKeyFilter atRoot = new ActuatorApiKeyFilter(new ApiKeyInterceptor(List.of("good-key")), "/");

		assertThat(statusFrom(atRoot, "/metrics")).isEqualTo(401);
		assertThat(statusFrom(atRoot, "/health")).isEqualTo(200);
	}

	@Test
	void aTrailingSlashOnTheBasePathIsIgnored() throws Exception {
		ActuatorApiKeyFilter slash = new ActuatorApiKeyFilter(new ApiKeyInterceptor(List.of("good-key")), "/ops/");

		assertThat(statusFrom(slash, "/ops/health")).isEqualTo(200);
		assertThat(statusFrom(slash, "/ops/metrics")).isEqualTo(401);
	}

	private static int statusFrom(ActuatorApiKeyFilter target, String uri) throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();
		target.doFilter(new MockHttpServletRequest("GET", uri), response, new MockFilterChain());
		return response.getStatus();
	}
}
