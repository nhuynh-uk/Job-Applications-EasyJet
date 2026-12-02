package uk.nhuynh.easyjet.turnperformance.api.web;

import module java.base;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.springframework.web.cors.CorsUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Per-client token bucket: each client address may make {@code requestsPerMinute} requests per
 * minute on average, with bursts up to the same number. It runs as an MVC interceptor (after
 * CORS processing) so a 429 is still readable by the browser and uses the normal problem shape.
 *
 * <p>Client identity is {@link HttpServletRequest#getRemoteAddr()}. Behind a trusted proxy,
 * enable {@code server.forward-headers-strategy=native} so this is the real client address;
 * without a proxy, never trust forwarded headers. For several instances or real abuse
 * protection, enforce limits at the gateway instead; this guards a single instance.
 *
 * <p>Memory and CPU are bounded: at most {@code maxTrackedClients} addresses are remembered. When
 * that many are active, further new addresses share one overflow bucket (so a flood of distinct
 * addresses is throttled together and cannot push out clients already being tracked), and the
 * scan that frees idle entries runs at most once per {@link #SWEEP_INTERVAL_NANOS}, not per request.
 */
public class RateLimitInterceptor implements HandlerInterceptor {

	private static final long NANOS_PER_MINUTE = 60_000_000_000L;
	private static final long IDLE_EVICTION_NANOS = 2 * NANOS_PER_MINUTE;
	private static final long SWEEP_INTERVAL_NANOS = NANOS_PER_MINUTE / 2;

	private final int capacity;
	private final int maxTrackedClients;
	private final LongSupplier clock;
	private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
	private final Bucket overflow;
	private long lastSweepAt;

	public RateLimitInterceptor(int requestsPerMinute, int maxTrackedClients) {
		this(requestsPerMinute, maxTrackedClients, System::nanoTime);
	}

	RateLimitInterceptor(int requestsPerMinute, int maxTrackedClients, LongSupplier clock) {
		this.capacity = requestsPerMinute;
		this.maxTrackedClients = maxTrackedClients;
		this.clock = clock;
		long now = clock.getAsLong();
		this.overflow = new Bucket(requestsPerMinute, now);
		this.lastSweepAt = now;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (CorsUtils.isPreFlightRequest(request)) {
			return true;
		}
		long now = clock.getAsLong();
		String client = request.getRemoteAddr();
		Bucket bucket = buckets.get(client);
		if (bucket == null) {
			bucket = admit(client, now);
		}
		long waitNanos = bucket.tryTake(now, capacity);
		if (waitNanos > 0) {
			throw new RateLimitExceededException(Math.max(1, (waitNanos + 999_999_999L) / 1_000_000_000L));
		}
		return true;
	}

	/** The bucket for a client not yet tracked: a new one while there is room, else the shared overflow bucket. */
	private synchronized Bucket admit(String client, long now) {
		Bucket existing = buckets.get(client);
		if (existing != null) {
			return existing;
		}
		if (buckets.size() >= maxTrackedClients && now - lastSweepAt >= SWEEP_INTERVAL_NANOS) {
			buckets.values().removeIf(bucket -> bucket.idleSince(now) > IDLE_EVICTION_NANOS);
			lastSweepAt = now;
		}
		if (buckets.size() >= maxTrackedClients) {
			return overflow;
		}
		Bucket created = new Bucket(capacity, now);
		buckets.put(client, created);
		return created;
	}

	int trackedClients() {
		return buckets.size();
	}

	private static final class Bucket {

		private double tokens;
		private long updatedAt;

		Bucket(int capacity, long now) {
			this.tokens = capacity;
			this.updatedAt = now;
		}

		/** Take one token; return 0 if allowed, otherwise the nanoseconds until one is available. */
		synchronized long tryTake(long now, int capacity) {
			double perNano = capacity / (double) NANOS_PER_MINUTE;
			tokens = Math.min(capacity, tokens + (now - updatedAt) * perNano);
			updatedAt = now;
			if (tokens >= 1) {
				tokens -= 1;
				return 0;
			}
			return (long) Math.ceil((1 - tokens) / perNano);
		}

		synchronized long idleSince(long now) {
			return now - updatedAt;
		}
	}
}
