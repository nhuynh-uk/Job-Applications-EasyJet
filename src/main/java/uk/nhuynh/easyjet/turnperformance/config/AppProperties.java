package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

@Validated
@ConfigurationProperties(prefix = "app")
public class AppProperties {

	@Valid
	private final Data data = new Data();
	@Valid
	private final Cors cors = new Cors();
	@Valid
	private final Airports airports = new Airports();
	@Valid
	private final Api api = new Api();
	@Valid
	private final Security security = new Security();
	@Valid
	private final RateLimit rateLimit = new RateLimit();

	public Data getData() {
		return data;
	}

	public Cors getCors() {
		return cors;
	}

	public Airports getAirports() {
		return airports;
	}

	public Api getApi() {
		return api;
	}

	public Security getSecurity() {
		return security;
	}

	public RateLimit getRateLimit() {
		return rateLimit;
	}

	public static class Data {

		@NotBlank
		private String eventsPath;

		@NotBlank
		private String slasPath;

		public String getEventsPath() {
			return eventsPath;
		}

		public void setEventsPath(String eventsPath) {
			this.eventsPath = eventsPath;
		}

		public String getSlasPath() {
			return slasPath;
		}

		public void setSlasPath(String slasPath) {
			this.slasPath = slasPath;
		}
	}

	public static class Cors {

		@NotEmpty
		private List<String> allowedOrigins = new ArrayList<>();

		public List<String> getAllowedOrigins() {
			return allowedOrigins;
		}

		public void setAllowedOrigins(List<String> allowedOrigins) {
			this.allowedOrigins = allowedOrigins;
		}
	}

	public static class Airports {

		/** IANA zone id per airport code, e.g. LGW=Europe/London. */
		@NotEmpty
		private Map<String, String> timeZones = new LinkedHashMap<>();

		public Map<String, String> getTimeZones() {
			return timeZones;
		}

		public void setTimeZones(Map<String, String> timeZones) {
			this.timeZones = timeZones;
		}
	}

	public static class Api {

		/** Longest inclusive date range a performance request may span. */
		@Min(1)
		private int maxRangeDays = 366;

		public int getMaxRangeDays() {
			return maxRangeDays;
		}

		public void setMaxRangeDays(int maxRangeDays) {
			this.maxRangeDays = maxRangeDays;
		}
	}

	public static class Security {

		/**
		 * Accepted values of the X-API-Key header. Empty (the default) disables the check so the
		 * supplied browser dashboard works locally; set it for any shared deployment.
		 */
		private List<String> apiKeys = new ArrayList<>();

		public List<String> getApiKeys() {
			return apiKeys;
		}

		public void setApiKeys(List<String> apiKeys) {
			this.apiKeys = apiKeys;
		}
	}

	public static class RateLimit {

		private boolean enabled = true;

		/** Sustained requests per minute allowed from one client address (also the burst size). */
		@Min(1)
		private int requestsPerMinute = 300;

		/** Upper bound on remembered client addresses, so the limiter's own memory is bounded. */
		@Min(1)
		private int maxTrackedClients = 10_000;

		public boolean isEnabled() {
			return enabled;
		}

		public void setEnabled(boolean enabled) {
			this.enabled = enabled;
		}

		public int getRequestsPerMinute() {
			return requestsPerMinute;
		}

		public void setRequestsPerMinute(int requestsPerMinute) {
			this.requestsPerMinute = requestsPerMinute;
		}

		public int getMaxTrackedClients() {
			return maxTrackedClients;
		}

		public void setMaxTrackedClients(int maxTrackedClients) {
			this.maxTrackedClients = maxTrackedClients;
		}
	}
}
