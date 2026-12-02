package uk.nhuynh.easyjet.turnperformance.api.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitInterceptorTest {

	private final AtomicLong now = new AtomicLong(0);
	private final RateLimitInterceptor limiter = new RateLimitInterceptor(3, 100, now::get);

	private boolean call(String address) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/airports/slas");
		request.setRemoteAddr(address);
		return limiter.preHandle(request, new MockHttpServletResponse(), new Object());
	}

	@Test
	void allowsABurstUpToTheLimitThenRejects() {
		assertThat(call("10.0.0.1")).isTrue();
		assertThat(call("10.0.0.1")).isTrue();
		assertThat(call("10.0.0.1")).isTrue();
		assertThatThrownBy(() -> call("10.0.0.1"))
			.isInstanceOf(RateLimitExceededException.class)
			.satisfies(e -> assertThat(((RateLimitExceededException) e).retryAfterSeconds()).isEqualTo(20));
	}

	@Test
	void refillsAtTheConfiguredRate() {
		for (int i = 0; i < 3; i++) {
			call("10.0.0.1");
		}
		now.addAndGet(20_000_000_000L); // 20 s at 3/min = one token

		assertThat(call("10.0.0.1")).isTrue();
		assertThatThrownBy(() -> call("10.0.0.1")).isInstanceOf(RateLimitExceededException.class);
	}

	@Test
	void neverRefillsAboveTheBurstSize() {
		now.addAndGet(3_600_000_000_000L); // an hour idle
		for (int i = 0; i < 3; i++) {
			assertThat(call("10.0.0.1")).isTrue();
		}
		assertThatThrownBy(() -> call("10.0.0.1")).isInstanceOf(RateLimitExceededException.class);
	}

	@Test
	void clientsAreLimitedIndependently() {
		for (int i = 0; i < 3; i++) {
			call("10.0.0.1");
		}
		assertThat(call("10.0.0.2")).isTrue();
	}

	@Test
	void retryAfterIsAtLeastOneSecond() {
		RateLimitInterceptor fast = new RateLimitInterceptor(600, 100, now::get);
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/airports/slas");
		for (int i = 0; i < 600; i++) {
			fast.preHandle(request, new MockHttpServletResponse(), new Object());
		}
		assertThatThrownBy(() -> fast.preHandle(request, new MockHttpServletResponse(), new Object()))
			.satisfies(e -> assertThat(((RateLimitExceededException) e).retryAfterSeconds()).isEqualTo(1));
	}

	@Test
	void corsPreflightIsNeverCounted() {
		for (int i = 0; i < 10; i++) {
			MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", "/api/airports/slas");
			preflight.addHeader("Origin", "http://localhost:5173");
			preflight.addHeader("Access-Control-Request-Method", "GET");
			assertThat(limiter.preHandle(preflight, new MockHttpServletResponse(), new Object())).isTrue();
		}
		assertThat(limiter.trackedClients()).isZero();
	}

	@Test
	void idleClientsAreEvictedSoMemoryStaysBounded() {
		RateLimitInterceptor small = new RateLimitInterceptor(3, 2, now::get);
		MockHttpServletRequest a = new MockHttpServletRequest();
		a.setRemoteAddr("10.0.0.1");
		MockHttpServletRequest b = new MockHttpServletRequest();
		b.setRemoteAddr("10.0.0.2");
		small.preHandle(a, new MockHttpServletResponse(), new Object());
		small.preHandle(b, new MockHttpServletResponse(), new Object());
		now.addAndGet(180_000_000_000L); // 3 minutes idle

		MockHttpServletRequest c = new MockHttpServletRequest();
		c.setRemoteAddr("10.0.0.3");
		small.preHandle(c, new MockHttpServletResponse(), new Object());

		assertThat(small.trackedClients()).isEqualTo(1);
	}

	@Test
	void clientsBeyondTheTrackingLimitShareOneOverflowBucketSoMemoryStaysBounded() {
		RateLimitInterceptor small = new RateLimitInterceptor(3, 2, now::get);
		callOn(small, "10.0.0.1");
		callOn(small, "10.0.0.2");

		for (int i = 0; i < 3; i++) {
			assertThat(callOn(small, "10.0.1." + i)).isTrue();
		}
		assertThatThrownBy(() -> callOn(small, "10.0.2.0")).isInstanceOf(RateLimitExceededException.class);
		assertThat(small.trackedClients()).isEqualTo(2);
	}

	@Test
	void trackedClientsKeepTheirOwnAllowanceWhileTheOverflowBucketIsExhausted() {
		RateLimitInterceptor small = new RateLimitInterceptor(3, 1, now::get);
		callOn(small, "10.0.0.1");
		for (int i = 0; i < 3; i++) {
			callOn(small, "10.0.1." + i);
		}

		assertThat(callOn(small, "10.0.0.1")).isTrue();
	}

	@Test
	void anUntrackedClientIsTrackedOnceAnIdleSlotIsSwept() {
		RateLimitInterceptor small = new RateLimitInterceptor(3, 1, now::get);
		callOn(small, "10.0.0.1");
		now.addAndGet(180_000_000_000L); // the first client has been idle for 3 minutes

		assertThat(callOn(small, "10.0.0.2")).isTrue();

		assertThat(small.trackedClients()).isEqualTo(1);
	}

	private boolean callOn(RateLimitInterceptor target, String address) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/airports/slas");
		request.setRemoteAddr(address);
		return target.preHandle(request, new MockHttpServletResponse(), new Object());
	}
}
