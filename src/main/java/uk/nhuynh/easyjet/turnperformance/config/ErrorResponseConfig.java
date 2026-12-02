package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import org.apache.catalina.core.StandardHost;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

import uk.nhuynh.easyjet.turnperformance.api.error.ProblemJsonErrorReportValve;

/** Installs {@link ProblemJsonErrorReportValve} on the embedded Tomcat host. */
@Component
public class ErrorResponseConfig implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

	@Override
	public void customize(TomcatServletWebServerFactory factory) {
		factory.addContextCustomizers(context -> {
			if (context.getParent() instanceof StandardHost host) {
				host.getPipeline().addValve(new ProblemJsonErrorReportValve());
			}
		});
	}
}
