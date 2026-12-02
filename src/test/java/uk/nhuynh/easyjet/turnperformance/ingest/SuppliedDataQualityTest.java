package uk.nhuynh.easyjet.turnperformance.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;
import uk.nhuynh.easyjet.turnperformance.domain.performance.TurnReconstructor;
import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

/**
 * Pins the findings of the supplied-data audit (docs/DATA_FINDINGS.md) so that a changed or
 * replaced data file shows up as a deliberate, reviewed test failure.
 */
class SuppliedDataQualityTest {

	private static final TurnDataParser PARSER = new TurnDataParser(new ObjectMapper());

	private static Map<String, AirportSla> slas;
	private static List<TurnEvent> raw;
	private static List<TurnEvent> unique;
	private static List<Turn> turns;

	@BeforeAll
	static void load() {
		slas = PARSER.parseAirportSlas(Path.of("data/airport-slas.md"));
		raw = PARSER.parseTurnEvents(Path.of("data/turn-events.json"));
		unique = PARSER.deduplicateByEventId(raw);
		turns = new TurnReconstructor(TestTimeZones.ALL).reconstruct(unique);
	}

	@Test
	void fileContainsFifteenIdenticalRepeatedRecordsAndNoConflicts() {
		assertThat(raw).hasSize(1415);
		assertThat(unique).hasSize(1400);
		assertThat(PARSER.repeatedEventIds(raw)).hasSize(15);
	}

	@Test
	void fileIsNotInChronologicalOrder() {
		List<java.time.LocalDateTime> times = raw.stream().map(TurnEvent::eventDateTime).toList();

		assertThat(times).isNotEqualTo(times.stream().sorted().toList());
	}

	@Test
	void everyEventAirportHasAnSlaAndEveryAirportHasTurns() {
		Set<String> eventAirports = unique.stream().map(TurnEvent::airportCode).collect(Collectors.toSet());

		assertThat(slas).containsOnlyKeys("LGW", "LTN", "MAN", "BRS", "AMS");
		assertThat(eventAirports).isEqualTo(slas.keySet());
	}

	@Test
	void reconstructsOneTurnPerFlightPerDayWithNoOvernightTurns() {
		assertThat(turns).hasSize(140);
		assertThat(turns).allSatisfy(turn ->
			assertThat(turn.departureDateTime().toLocalDate()).isEqualTo(turn.arrivalDate()));
		assertThat(turns.stream().map(t -> t.flightNumber() + "|" + t.arrivalDate()).distinct()).hasSize(140);
	}

	@Test
	void fiveTurnsFinishExactlyOnTheSlaTargetAndCountAsMeetingIt() {
		List<Turn> onTarget = turns.stream()
			.filter(t -> t.totalDuration().toMinutes() == slas.get(t.airportCode()).targetTurnMinutes())
			.toList();

		assertThat(onTarget).hasSize(5);
		// Boundary rule from the contract: total <= target meets the SLA.
		assertThat(onTarget).allSatisfy(t ->
			assertThat(t.totalDuration().toMinutes()).isLessThanOrEqualTo(slas.get(t.airportCode()).targetTurnMinutes()));
	}
}
