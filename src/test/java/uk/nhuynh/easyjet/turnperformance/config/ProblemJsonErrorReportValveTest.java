package uk.nhuynh.easyjet.turnperformance.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.catalina.Context;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.core.StandardHost;
import org.apache.catalina.valves.ErrorReportValve;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.tomcat.TomcatContextCustomizer;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;

class ProblemJsonErrorReportValveTest {

	private final ProblemJsonErrorReportValve valve = new ProblemJsonErrorReportValve();
	private final Request request = mock(Request.class);
	private final Response response = mock(Response.class);
	private final ByteArrayOutputStream written = new ByteArrayOutputStream();

	private void givenResponse(int status, long alreadyWritten, boolean firstErrorReport) throws IOException {
		when(response.getStatus()).thenReturn(status);
		when(response.getContentWritten()).thenReturn(alreadyWritten);
		when(response.setErrorReported()).thenReturn(firstErrorReport);
		when(response.getOutputStream()).thenReturn(new ServletOutputStream() {
			@Override
			public void write(int b) {
				written.write(b);
			}

			@Override
			public boolean isReady() {
				return true;
			}

			@Override
			public void setWriteListener(WriteListener listener) {
			}
		});
	}

	@Test
	void writesAGenericProblemDocumentForAClientError() throws IOException {
		givenResponse(404, 0, true);

		valve.report(request, response, null);

		assertThat(written.toString(StandardCharsets.UTF_8)).isEqualTo(
			"{\"type\":\"about:blank\",\"title\":\"Not Found\",\"status\":404,"
				+ "\"detail\":\"The request could not be processed.\"}");
		verify(response).setContentType("application/problem+json");
		verify(response).finishResponse();
	}

	@Test
	void usesAGenericTitleForAnUnknownStatusCode() throws IOException {
		givenResponse(599, 0, true);

		valve.report(request, response, null);

		assertThat(written.toString(StandardCharsets.UTF_8)).contains("\"title\":\"Error\"").contains("\"status\":599");
	}

	@Test
	void neverIncludesTheThrowableMessage() throws IOException {
		givenResponse(500, 0, true);

		valve.report(request, response, new IllegalStateException("secret internal detail"));

		assertThat(written.toString(StandardCharsets.UTF_8)).doesNotContain("secret").doesNotContain("Illegal");
	}

	@Test
	void doesNothingForASuccessfulResponse() throws IOException {
		givenResponse(200, 0, true);

		valve.report(request, response, null);

		assertThat(written.size()).isZero();
		verify(response, never()).finishResponse();
	}

	@Test
	void doesNotOverwriteABodyThatWasAlreadyWritten() throws IOException {
		givenResponse(500, 42, true);

		valve.report(request, response, null);

		assertThat(written.size()).isZero();
	}

	@Test
	void doesNotReportTheSameErrorTwice() throws IOException {
		givenResponse(500, 0, false);

		valve.report(request, response, null);

		assertThat(written.size()).isZero();
	}

	@Test
	void swallowsAnIoErrorFromAClientThatHasGone() throws IOException {
		when(response.getStatus()).thenReturn(500);
		when(response.getContentWritten()).thenReturn(0L);
		when(response.setErrorReported()).thenReturn(true);
		when(response.getOutputStream()).thenThrow(new IOException("broken pipe"));

		valve.report(request, response, null);

		verify(response, never()).finishResponse();
	}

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
