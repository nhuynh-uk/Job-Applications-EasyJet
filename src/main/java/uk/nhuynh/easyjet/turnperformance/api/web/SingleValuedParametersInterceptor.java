package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

import java.util.Map;

import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Rejects a repeated query parameter ({@code ?from=a&from=b}). Without this, Spring would
 * quietly use the first value, so a client bug would go unnoticed and results would depend on
 * parameter order.
 */
public class SingleValuedParametersInterceptor implements HandlerInterceptor {

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		for (Map.Entry<String, String[]> parameter : request.getParameterMap().entrySet()) {
			if (parameter.getValue().length > 1) {
				throw new RepeatedParameterException(sanitise(parameter.getKey()));
			}
		}
		return true;
	}

	/** The name is echoed back, so cap its length and strip control characters. */
	private static String sanitise(String name) {
		String cleaned = name.replaceAll("\\p{Cntrl}", "?");
		return cleaned.length() > 32 ? cleaned.substring(0, 32) + "..." : cleaned;
	}
}
