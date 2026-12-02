package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Applies the API-key check to the actuator endpoints, which {@link ApiKeyInterceptor} cannot
 * reach because they are not Spring MVC controllers. Without it, turning keys on would protect
 * {@code /api/**} but leave {@code /actuator/metrics} readable. Only the health endpoint stays
 * open, for probes. Off when no keys are configured.
 *
 * <p>It is told the actuator's base path (normally {@code /actuator}), so moving the actuator with
 * {@code management.endpoints.web.base-path} moves the protection with it.
 *
 * <p>The path is read the way Spring MVC reads it (decoded, without path parameters), so an
 * encoded spelling such as {@code /%61ctuator/metrics} cannot slip past the check. It is
 * answered here, not by the error handlers, so it writes the same generic problem document itself.
 * A separate management port is still the better deployment, since this filter does not run there.
 */
public class ActuatorApiKeyFilter extends OncePerRequestFilter {

	private final ApiKeyInterceptor apiKeys;
	private final String healthPath;

	/** @param basePath where the actuator is served, for example {@code /actuator} */
	public ActuatorApiKeyFilter(ApiKeyInterceptor apiKeys, String basePath) {
		this.apiKeys = apiKeys;
		this.healthPath = withoutTrailingSlash(basePath) + "/health";
	}

	/** The base path with no trailing slash, so an actuator served at the root becomes the empty string. */
	public static String withoutTrailingSlash(String basePath) {
		return basePath.endsWith("/") ? basePath.substring(0, basePath.length() - 1) : basePath;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		if (!apiKeys.enabled() || CorsUtils.isPreFlightRequest(request)) {
			return true;
		}
		String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
		return path.equals(healthPath) || path.startsWith(healthPath + "/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
		throws ServletException, IOException {
		if (apiKeys.accepts(request)) {
			chain.doFilter(request, response);
			return;
		}
		// The request id is a validated token (see RequestIdFilter), so it needs no JSON escaping.
		String requestId = RequestIdFilter.currentRequestId(request);
		String body = "{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\""
			+ ApiKeyRequiredException.MESSAGE + "\""
			+ (requestId == null ? "" : ",\"requestId\":\"" + requestId + "\"") + "}";
		response.setStatus(HttpStatus.UNAUTHORIZED.value());
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE, ApiKeyInterceptor.CHALLENGE);
		response.setContentType("application/problem+json");
		response.setCharacterEncoding(StandardCharsets.UTF_8);
		response.getWriter().write(body);
	}
}
