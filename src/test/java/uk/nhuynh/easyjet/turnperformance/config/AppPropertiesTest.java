package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class AppPropertiesTest {

	@Test
	void shouldStoreDataPaths() {
		AppProperties properties = new AppProperties();

		properties.getData().setEventsPath("/tmp/events.json");
		properties.getData().setSlasPath("/tmp/slas.md");

		assertThat(properties.getData().getEventsPath()).isEqualTo("/tmp/events.json");
		assertThat(properties.getData().getSlasPath()).isEqualTo("/tmp/slas.md");
	}

	@Test
	void shouldStoreAllowedOrigins() {
		AppProperties properties = new AppProperties();
		List<String> origins = List.of("http://localhost:5173", "http://localhost:4173");

		properties.getCors().setAllowedOrigins(origins);

		assertThat(properties.getCors().getAllowedOrigins()).containsExactlyElementsOf(origins);
	}
}
