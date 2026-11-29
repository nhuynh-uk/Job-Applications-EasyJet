package uk.nhuynh.easyjet.turnperformance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class TurnTest {

	private static final LocalDateTime ARRIVAL = LocalDateTime.parse("2026-08-03T23:50:00");
	private static final LocalDateTime DEPARTURE = LocalDateTime.parse("2026-08-04T00:20:30");

	@Test
	void arrivalDateIsLocalDateOfArrivalNotDeparture() {
		Turn turn = new Turn("EZY1", "LGW", ARRIVAL, DEPARTURE, List.of());

		assertThat(turn.arrivalDate()).isEqualTo(LocalDate.parse("2026-08-03"));
	}

	@Test
	void totalDurationKeepsSecondsPrecision() {
		Turn turn = new Turn("EZY1", "LGW", ARRIVAL, DEPARTURE, List.of());

		assertThat(turn.totalDuration()).isEqualTo(Duration.ofSeconds(30 * 60 + 30));
	}

	@Test
	void operationsAreDefensivelyCopiedAndImmutable() {
		TurnOperation op = new TurnOperation(EventType.aircraftCleaning, ARRIVAL, ARRIVAL.plusMinutes(5));
		List<TurnOperation> source = new ArrayList<>(List.of(op));

		Turn turn = new Turn("EZY1", "LGW", ARRIVAL, DEPARTURE, source);
		source.clear();

		assertThat(turn.operations()).containsExactly(op);
		assertThatThrownBy(() -> turn.operations().add(op)).isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	void operationDurationIsElapsedTimeBetweenStartAndCompletion() {
		TurnOperation op = new TurnOperation(
			EventType.aircraftLoading, LocalDateTime.parse("2026-08-03T06:16:00"), LocalDateTime.parse("2026-08-03T06:26:45"));

		assertThat(op.duration()).isEqualTo(Duration.ofSeconds(10 * 60 + 45));
	}
}
