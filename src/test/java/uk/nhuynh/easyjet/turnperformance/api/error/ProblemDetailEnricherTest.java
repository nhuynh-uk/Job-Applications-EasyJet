package uk.nhuynh.easyjet.turnperformance.api.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProblemDetailEnricherTest {

	@Test
	void encodePathKeepsValidEscapesAndEncodesTheRest() {
		assertThat(ProblemDetailEnricher.encodePath("/a%20b")).isEqualTo("/a%20b");
		assertThat(ProblemDetailEnricher.encodePath("/a b")).isEqualTo("/a%20b");
		assertThat(ProblemDetailEnricher.encodePath("/100%")).isEqualTo("/100%25");
		assertThat(ProblemDetailEnricher.encodePath("/%zz")).isEqualTo("/%25zz");
		assertThat(ProblemDetailEnricher.encodePath("/caf\u00e9")).isEqualTo("/caf%C3%A9");
		assertThat(ProblemDetailEnricher.encodePath("/a?b#c")).isEqualTo("/a%3Fb%23c");
	}
}
