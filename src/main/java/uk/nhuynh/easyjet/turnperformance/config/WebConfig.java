package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.ShallowEtagHeaderFilter;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.WebContentInterceptor;

import uk.nhuynh.easyjet.turnperformance.api.web.ActuatorApiKeyFilter;
import uk.nhuynh.easyjet.turnperformance.api.web.ApiKeyInterceptor;
import uk.nhuynh.easyjet.turnperformance.api.web.RateLimitInterceptor;
import uk.nhuynh.easyjet.turnperformance.api.web.RequestIdFilter;
import uk.nhuynh.easyjet.turnperformance.api.web.SingleValuedParametersInterceptor;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	private final AppProperties appProperties;
	private final ApiKeyInterceptor apiKeys;

	public WebConfig(AppProperties appProperties) {
		this.appProperties = appProperties;
		this.apiKeys = new ApiKeyInterceptor(appProperties.getSecurity().getApiKeys());
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		// Order matters: rate limiting first (it also slows down API-key guessing), then
		// authentication, then input checks.
		AppProperties.RateLimit rateLimit = appProperties.getRateLimit();
		if (rateLimit.isEnabled()) {
			registry.addInterceptor(new RateLimitInterceptor(
				rateLimit.getRequestsPerMinute(), rateLimit.getMaxTrackedClients())).addPathPatterns("/api/**");
		}
		registry.addInterceptor(apiKeys).addPathPatterns("/api/**");
		registry.addInterceptor(new SingleValuedParametersInterceptor()).addPathPatterns("/api/**");

		// The data only changes when the application restarts, so clients may cache but must
		// revalidate; the ETag filter below makes revalidation cheap (304 Not Modified).
		WebContentInterceptor caching = new WebContentInterceptor();
		caching.addCacheMapping(CacheControl.noCache(), "/api/**");
		registry.addInterceptor(caching).addPathPatterns("/api/**");
	}

	/** Runs just after {@link RequestIdFilter}, so a refusal still carries the request id. */
	@Bean
	public FilterRegistrationBean<ActuatorApiKeyFilter> actuatorApiKeyFilter() {
		FilterRegistrationBean<ActuatorApiKeyFilter> registration =
			new FilterRegistrationBean<>(new ActuatorApiKeyFilter(apiKeys));
		registration.addUrlPatterns("/actuator", "/actuator/*");
		registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
		return registration;
	}

	@Bean
	public FilterRegistrationBean<ShallowEtagHeaderFilter> apiEtagFilter() {
		FilterRegistrationBean<ShallowEtagHeaderFilter> registration =
			new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
		registration.addUrlPatterns("/api/*");
		return registration;
	}

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/**")
			.allowedOrigins(appProperties.getCors().getAllowedOrigins().toArray(String[]::new))
			.allowedMethods("GET", "OPTIONS")
			.allowedHeaders("*")
			.exposedHeaders(RequestIdFilter.HEADER, HttpHeaders.RETRY_AFTER);
	}
}
