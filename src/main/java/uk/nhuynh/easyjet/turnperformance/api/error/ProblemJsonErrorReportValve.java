package uk.nhuynh.easyjet.turnperformance.api.error;

import module java.base;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ErrorReportValve;
import org.springframework.http.HttpStatus;

/**
 * Replaces Tomcat's HTML error page with an RFC 9457 problem document. Requests rejected by
 * the web container itself (for example an invalid percent-encoding or an encoded slash in a
 * path) never reach Spring MVC, so {@code ApiExceptionHandler} cannot format them; this valve
 * makes every error leave the service in the same shape. The body is generic on purpose: it
 * never includes the request, the exception or the server version.
 */
public class ProblemJsonErrorReportValve extends ErrorReportValve {

	@Override
	protected void report(Request request, Response response, Throwable throwable) {
		int status = response.getStatus();
		if (status < 400 || response.getContentWritten() > 0 || !response.setErrorReported()) {
			return;
		}
		HttpStatus resolved = HttpStatus.resolve(status);
		String title = resolved != null ? resolved.getReasonPhrase() : "Error";
		// Same shape as Spring's problem documents: "type" is omitted because it defaults to about:blank.
		String body = "{\"title\":\"" + title + "\",\"status\":" + status
			+ ",\"detail\":\"The request could not be processed.\"}";
		try {
			response.setContentType("application/problem+json");
			response.setCharacterEncoding(StandardCharsets.UTF_8);
			response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
			response.finishResponse();
		} catch (IOException | IllegalStateException ignored) {
			// The client has gone away or the response is already committed; nothing more to do.
		}
	}
}
