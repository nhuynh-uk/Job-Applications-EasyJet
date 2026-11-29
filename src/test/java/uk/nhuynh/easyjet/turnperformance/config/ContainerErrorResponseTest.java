package uk.nhuynh.easyjet.turnperformance.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Requests that the web container rejects before Spring MVC sees them must still produce a
 * problem document, with no HTML, request echo or server version.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ContainerErrorResponseTest {

	@LocalServerPort
	private int port;

	@Test
	void encodedSlashInTheAirportCodeIsAProblemDocument() throws IOException {
		String response = rawRequest("GET /api/airports/L%2FW/performance?from=2026-08-03&to=2026-08-09 HTTP/1.1");

		assertThat(response).startsWith("HTTP/1.1 400");
		assertThat(response).containsIgnoringCase("Content-Type: application/problem+json");
		assertThat(body(response)).isEqualTo(
			"{\"title\":\"Bad Request\",\"status\":400,"
				+ "\"detail\":\"The request could not be processed.\"}");
	}

	@Test
	void invalidPercentEncodingIsAProblemDocument() throws IOException {
		String response = rawRequest("GET /api/airports/%zz HTTP/1.1");

		assertThat(response).startsWith("HTTP/1.1 400");
		assertThat(response).containsIgnoringCase("application/problem+json");
		assertThat(body(response)).contains("\"status\":400");
	}

	@Test
	void theResponseNeverLeaksServerDetails() throws IOException {
		String response = rawRequest("GET /api/airports/%zz HTTP/1.1");

		assertThat(response).doesNotContainIgnoringCase("<html")
			.doesNotContainIgnoringCase("tomcat")
			.doesNotContainIgnoringCase("exception")
			.doesNotContain("%zz");
	}

	@Test
	void traceRejectedByTheContainerIsAProblemDocumentNotSpringBootsDefaultJson() throws IOException {
		String response = rawRequest("TRACE /api/airports/slas HTTP/1.1");

		assertThat(response).startsWith("HTTP/1.1 405");
		assertThat(response).containsIgnoringCase("application/problem+json");
		assertThat(body(response)).contains("\"status\":405").doesNotContain("timestamp");
	}

	@Test
	void directRequestToTheErrorPathIsA404ProblemOverRealHttp() throws IOException {
		String response = rawRequest("GET /error HTTP/1.1");

		assertThat(response).startsWith("HTTP/1.1 404");
		assertThat(body(response)).contains("\"status\":404").doesNotContain("timestamp").doesNotContain("999");
	}

	@Test
	void normalRequestsAreUnaffected() throws IOException {
		String response = rawRequest("GET /api/airports/slas HTTP/1.1");

		assertThat(response).startsWith("HTTP/1.1 200");
		assertThat(body(response)).contains("\"airportCode\":\"LGW\"");
	}

	private String rawRequest(String requestLine) throws IOException {
		try (Socket socket = new Socket("localhost", port)) {
			socket.getOutputStream().write((requestLine + "\r\nHost: localhost\r\nConnection: close\r\n\r\n")
				.getBytes(StandardCharsets.US_ASCII));
			return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static String body(String response) {
		int split = response.indexOf("\r\n\r\n");
		String body = split < 0 ? "" : response.substring(split + 4).trim();
		// Chunked responses wrap the JSON in size lines; keep just the JSON object.
		int start = body.indexOf('{');
		int end = body.lastIndexOf('}');
		return start >= 0 && end >= start ? body.substring(start, end + 1) : body;
	}
}
