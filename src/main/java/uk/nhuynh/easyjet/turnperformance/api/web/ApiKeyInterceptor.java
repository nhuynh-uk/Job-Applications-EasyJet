package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Optional shared-secret authentication. Off when no keys are configured (the default, so the
 * supplied browser dashboard keeps working locally). When keys are set, every API request must
 * send one of them in {@code X-API-Key}; keys are compared in constant time and never logged.
 *
 * <p>This is a minimal control for a single service. A real deployment would put OAuth2/OIDC
 * at the gateway or use Spring Security's resource-server support instead.
 */
public class ApiKeyInterceptor implements HandlerInterceptor {

	public static final String HEADER = "X-API-Key";

	private final List<byte[]> keys;

	public ApiKeyInterceptor(List<String> keys) {
		this.keys = keys.stream()
			.filter(key -> key != null && !key.isBlank())
			.map(key -> key.trim().getBytes(StandardCharsets.UTF_8))
			.toList();
	}

	public boolean enabled() {
		return !keys.isEmpty();
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (!enabled() || CorsUtils.isPreFlightRequest(request)) {
			return true;
		}
		String supplied = request.getHeader(HEADER);
		if (supplied == null) {
			throw new ApiKeyRequiredException();
		}
		byte[] candidate = supplied.getBytes(StandardCharsets.UTF_8);
		boolean match = false;
		for (byte[] key : keys) {
			match |= MessageDigest.isEqual(key, candidate);
		}
		if (!match) {
			throw new ApiKeyRequiredException();
		}
		return true;
	}
}
