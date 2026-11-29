package uk.nhuynh.easyjet.turnperformance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

class TurnTest {

	private static final ZonedDateTime ARRIVAL = LocalDateTime.parse("2026-08-03T23:50:00").atZone(TestTimeZones.LONDON);
	private static final ZonedDateTime DEPARTURE = LocalDateTime.parse("2026-08-04T00:20:30").atZone(TestTimeZones.LONDON);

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
			EventType.aircraftLoading,
			LocalDateTime.parse("2026-08-03T06:16:00").atZone(TestTimeZones.LONDON),
			LocalDateTime.parse("2026-08-03T06:26:45").atZone(TestTimeZones.LONDON));

		assertThat(op.duration()).isEqualTo(Duration.ofSeconds(10 * 60 + 45));
	}

	@Test
	void durationIsRealElapsedTimeWhenClocksGoForward() {
		// UK clocks go forward at 01:00 on 2026-03-29: 00:50 GMT then 02:20 BST is only 30 real minutes.
		Turn turn = new Turn("EZY1", "LGW",
			LocalDateTime.parse("2026-03-29T00:50:00").atZone(TestTimeZones.LONDON),
			LocalDateTime.parse("2026-03-29T02:20:00").atZone(TestTimeZones.LONDON), List.of());

		assertThat(turn.totalDuration()).isEqualTo(Duration.ofMinutes(30));
	}

	@Test
	void durationIsRealElapsedTimeWhenClocksGoBack() {
		// UK clocks go back at 02:00 BST on 2026-10-25: 00:50 BST then 02:20 GMT is 150 real minutes.
		Turn turn = new Turn("EZY1", "LGW",
			LocalDateTime.parse("2026-10-25T00:50:00").atZone(TestTimeZones.LONDON),
			LocalDateTime.parse("2026-10-25T02:20:00").atZone(TestTimeZones.LONDON), List.of());

		assertThat(turn.totalDuration()).isEqualTo(Duration.ofMinutes(150));
	}
}
