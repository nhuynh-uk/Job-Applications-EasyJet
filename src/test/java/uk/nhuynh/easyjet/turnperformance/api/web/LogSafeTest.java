package uk.nhuynh.easyjet.turnperformance.api.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogSafeTest {

	@Test
	void leavesOrdinaryTextUnchanged() {
		assertThat(LogSafe.printable("/api/airports/LGW/performance?from=2026-08-03"))
			.isEqualTo("/api/airports/LGW/performance?from=2026-08-03");
	}

	@Test
	void replacesControlCharactersSoAValueCannotStartAForgedLogLine() {
		assertThat(LogSafe.printable("a\r\nb\tc")).isEqualTo("a??b?c");
	}

	@Test
	void keepsAValueOfExactly200Characters() {
		assertThat(LogSafe.printable("x".repeat(200))).isEqualTo("x".repeat(200));
	}

	@Test
	void truncatesLongerValuesTo200CharactersAndMarksTheCut() {
		assertThat(LogSafe.printable("x".repeat(500))).isEqualTo("x".repeat(200) + "...");
	}
}
