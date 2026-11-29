package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

@Validated
@ConfigurationProperties(prefix = "app")
public class AppProperties {

	@Valid
	private final Data data = new Data();
	@Valid
	private final Cors cors = new Cors();

	public Data getData() {
		return data;
	}

	public Cors getCors() {
		return cors;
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
}
