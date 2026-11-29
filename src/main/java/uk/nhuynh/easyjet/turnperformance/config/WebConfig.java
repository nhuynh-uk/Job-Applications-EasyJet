package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	private final AppProperties appProperties;

	public WebConfig(AppProperties appProperties) {
		this.appProperties = appProperties;
	}

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/**")
			.allowedOrigins(appProperties.getCors().getAllowedOrigins().toArray(String[]::new))
			.allowedMethods("GET", "OPTIONS")
			.allowedHeaders("*");
	}
}
