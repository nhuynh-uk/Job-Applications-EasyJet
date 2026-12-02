package uk.nhuynh.easyjet.turnperformance.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.apache.catalina.Context;
import org.apache.catalina.core.StandardHost;
import org.apache.catalina.valves.ErrorReportValve;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.tomcat.TomcatContextCustomizer;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;

import uk.nhuynh.easyjet.turnperformance.api.error.ProblemJsonErrorReportValve;

class ErrorResponseConfigTest {

	@Test
	void isInstalledOnTheTomcatHost() {
		TomcatServletWebServerFactory factory = mock(TomcatServletWebServerFactory.class);
		new ErrorResponseConfig().customize(factory);
		ArgumentCaptor<TomcatContextCustomizer> captor = ArgumentCaptor.forClass(TomcatContextCustomizer.class);
		verify(factory).addContextCustomizers(captor.capture());

		StandardHost host = new StandardHost();
		Context context = mock(Context.class);
		when(context.getParent()).thenReturn(host);
		captor.getValue().customize(context);

		assertThat(host.getPipeline().getValves()).anyMatch(ProblemJsonErrorReportValve.class::isInstance);
		assertThat(host.getPipeline().getValves()).noneMatch(
			v -> v instanceof ErrorReportValve && !(v instanceof ProblemJsonErrorReportValve));
	}

	@Test
	void ignoresAContextWhoseParentIsNotAHost() {
		TomcatServletWebServerFactory factory = mock(TomcatServletWebServerFactory.class);
		new ErrorResponseConfig().customize(factory);
		ArgumentCaptor<TomcatContextCustomizer> captor = ArgumentCaptor.forClass(TomcatContextCustomizer.class);
		verify(factory).addContextCustomizers(captor.capture());

		Context context = mock(Context.class);
		when(context.getParent()).thenReturn(null);

		captor.getValue().customize(context);

		verify(context, never()).addChild(any());
	}
}
