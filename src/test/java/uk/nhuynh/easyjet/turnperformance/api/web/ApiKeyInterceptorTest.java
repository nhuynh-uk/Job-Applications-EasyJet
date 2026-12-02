package uk.nhuynh.easyjet.turnperformance.api.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiKeyInterceptorTest {

	private static boolean call(ApiKeyInterceptor interceptor, String key) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/airports/slas");
		if (key != null) {
			request.addHeader(ApiKeyInterceptor.HEADER, key);
		}
		return interceptor.preHandle(request, new MockHttpServletResponse(), new Object());
	}

	@Test
	void disabledWhenNoUsableKeysAreConfigured() {
		ApiKeyInterceptor interceptor = new ApiKeyInterceptor(Arrays.asList("", "  ", null));

		assertThat(interceptor.enabled()).isFalse();
		assertThat(call(interceptor, null)).isTrue();
	}

	@Test
	void keysAreTrimmedAndComparedExactly() {
		ApiKeyInterceptor interceptor = new ApiKeyInterceptor(List.of(" secret "));

		assertThat(call(interceptor, "secret")).isTrue();
		assertThatThrownBy(() -> call(interceptor, "Secret")).isInstanceOf(ApiKeyRequiredException.class);
		assertThatThrownBy(() -> call(interceptor, "secret2")).isInstanceOf(ApiKeyRequiredException.class);
		assertThatThrownBy(() -> call(interceptor, "")).isInstanceOf(ApiKeyRequiredException.class);
		assertThatThrownBy(() -> call(interceptor, null)).isInstanceOf(ApiKeyRequiredException.class);
	}
}
