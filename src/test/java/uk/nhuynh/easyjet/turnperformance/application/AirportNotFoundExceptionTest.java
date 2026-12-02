package uk.nhuynh.easyjet.turnperformance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AirportNotFoundExceptionTest {

	@Test
	void airportNotFoundMessageEchoesShortCodesAsIs() {
		assertThat(new AirportNotFoundException("XXX").getMessage()).isEqualTo("Unknown airport code 'XXX'");
	}

	@Test
	void airportNotFoundMessageTruncatesLongInputSoItCannotBeReflectedAtLength() {
		String message = new AirportNotFoundException("A".repeat(5000)).getMessage();

		assertThat(message).isEqualTo("Unknown airport code '" + "A".repeat(16) + "...'");
	}

	@Test
	void airportNotFoundMessageReplacesControlCharacters() {
		String message = new AirportNotFoundException("L\nG\tW\r").getMessage();

		assertThat(message).isEqualTo("Unknown airport code 'L?G?W?'");
		assertThatThrownBy(() -> {
			throw new AirportNotFoundException("\u0000");
		}).hasMessageNotContaining("\u0000");
	}
}
