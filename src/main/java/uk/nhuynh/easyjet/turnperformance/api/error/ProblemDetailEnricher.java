package uk.nhuynh.easyjet.turnperformance.api.error;

import module java.base;

import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

import uk.nhuynh.easyjet.turnperformance.api.web.LogSafe;
import uk.nhuynh.easyjet.turnperformance.api.web.RequestIdFilter;

/**
 * Gives every problem document produced by Spring MVC the same shape: {@code instance} is
 * the request path (the original path when the error was forwarded to {@code /error}) and
 * {@code requestId} matches the {@code X-Request-Id} header and the logs.
 */
@RestControllerAdvice
public class ProblemDetailEnricher implements ResponseBodyAdvice<Object> {

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return true;
	}

	@Override
	public Object beforeBodyWrite(
		Object body,
		MethodParameter returnType,
		MediaType selectedContentType,
		Class<? extends HttpMessageConverter<?>> selectedConverterType,
		ServerHttpRequest request,
		ServerHttpResponse response
	) {
		if (body instanceof ProblemDetail problem && request instanceof ServletServerHttpRequest servlet) {
			HttpServletRequest http = servlet.getServletRequest();
			Object forwardedFrom = http.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
			String path = forwardedFrom instanceof String original ? original : http.getRequestURI();
			problem.setInstance(URI.create(encodePath(LogSafe.printable(path))));
			String requestId = RequestIdFilter.currentRequestId(http);
			if (requestId != null) {
				problem.setProperty("requestId", requestId);
			}
		}
		return body;
	}

	/**
	 * The request URI is already percent-encoded by the client, so keep valid escapes as they
	 * are (re-encoding them would turn %20 into %2520) and encode only characters that are not
	 * legal in a URI path, so {@link URI#create} can never fail.
	 */
	static String encodePath(String path) {
		StringBuilder encoded = new StringBuilder();
		byte[] bytes = path.getBytes(StandardCharsets.UTF_8);
		for (int i = 0; i < bytes.length; i++) {
			char c = (char) (bytes[i] & 0xff);
			boolean validEscape = c == '%' && i + 2 < bytes.length && isHex(bytes[i + 1]) && isHex(bytes[i + 2]);
			if (isPathChar(c) || validEscape) {
				encoded.append(c);
			} else {
				encoded.append('%').append(String.format("%02X", bytes[i] & 0xff));
			}
		}
		return encoded.toString();
	}

	private static boolean isPathChar(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
			|| "/-._~!$&'()*+,;=:@".indexOf(c) >= 0;
	}

	private static boolean isHex(byte b) {
		return (b >= '0' && b <= '9') || (b >= 'a' && b <= 'f') || (b >= 'A' && b <= 'F');
	}
}
