package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Answers.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.config.annotation.CorsRegistration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

class WebConfigTest {

	@Test
	void shouldConfigureCorsFromProperties() {
		AppProperties appProperties = new AppProperties();
		appProperties.getCors().setAllowedOrigins(List.of("http://localhost:5173"));
		WebConfig webConfig = new WebConfig(appProperties, "/actuator");

		CorsRegistry registry = mock(CorsRegistry.class);
		CorsRegistration registration = mock(CorsRegistration.class, RETURNS_SELF);
		when(registry.addMapping("/**")).thenReturn(registration);

		webConfig.addCorsMappings(registry);

		verify(registry).addMapping("/**");
		verify(registration).allowedOrigins(eq("http://localhost:5173"));
		verify(registration).allowedMethods("GET", "OPTIONS");
		verify(registration).allowedHeaders("*");
	}
}
