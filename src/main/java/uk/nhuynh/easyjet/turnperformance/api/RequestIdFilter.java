package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Gives every request a correlation id and writes one access-log line when it completes.
 *
 * <p>An incoming {@code X-Request-Id} is reused when it is a safe token (so a gateway's id
 * flows through); otherwise a new UUID is generated. The id is put in the logging MDC as
 * {@code requestId} (see {@code logging.pattern.correlation}), returned in the
 * {@code X-Request-Id} response header, and added to problem documents.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

	public static final String HEADER = "X-Request-Id";
	public static final String MDC_KEY = "requestId";
	public static final String ATTRIBUTE = RequestIdFilter.class.getName() + ".requestId";

	private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");
	private static final Logger accessLog = LoggerFactory.getLogger("http.access");

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
		throws ServletException, IOException {
		String incoming = request.getHeader(HEADER);
		String requestId = incoming != null && SAFE_ID.matcher(incoming).matches()
			? incoming
			: UUID.randomUUID().toString();

		long started = System.nanoTime();
		MDC.put(MDC_KEY, requestId);
		request.setAttribute(ATTRIBUTE, requestId);
		response.setHeader(HEADER, requestId);
		try {
			chain.doFilter(request, response);
		} finally {
			long millis = (System.nanoTime() - started) / 1_000_000;
			accessLog.info("{} {} -> {} in {} ms",
				request.getMethod(), printable(pathAndQuery(request)), response.getStatus(), millis);
			MDC.remove(MDC_KEY);
		}
	}

	/** The id for the current request, or null outside a request. */
	public static String currentRequestId(HttpServletRequest request) {
		Object id = request.getAttribute(ATTRIBUTE);
		return id instanceof String value ? value : null;
	}

	private static String pathAndQuery(HttpServletRequest request) {
		String query = request.getQueryString();
		return query == null ? request.getRequestURI() : request.getRequestURI() + "?" + query;
	}

	/** Request values are client-controlled: cap the length and strip control characters (log injection). */
	static String printable(String value) {
		String cleaned = value.replaceAll("\\p{Cntrl}", "?");
		return cleaned.length() > 200 ? cleaned.substring(0, 200) + "..." : cleaned;
	}
}
