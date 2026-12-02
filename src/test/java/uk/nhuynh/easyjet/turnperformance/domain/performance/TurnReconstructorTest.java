package uk.nhuynh.easyjet.turnperformance.domain.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;
import uk.nhuynh.easyjet.turnperformance.ingest.TurnDataParser;
import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

class TurnReconstructorTest {

	private final TurnReconstructor reconstructor = new TurnReconstructor(TestTimeZones.ALL);
	private int sequence;

	@Test
	void reconstructsCompleteTurnWithOperationDurations() {
		List<Turn> turns = reconstructor.reconstruct(completeTurn("EZY8101", "LGW", "2026-08-03T06:02:00"));

		assertThat(turns).hasSize(1);
		Turn turn = turns.getFirst();
		assertThat(turn.flightNumber()).isEqualTo("EZY8101");
		assertThat(turn.airportCode()).isEqualTo("LGW");
		assertThat(turn.arrivalDateTime().toLocalDateTime()).isEqualTo(LocalDateTime.parse("2026-08-03T06:02:00"));
		assertThat(turn.departureDateTime().toLocalDateTime()).isEqualTo(LocalDateTime.parse("2026-08-03T06:36:00"));
		assertThat(turn.arrivalDate()).isEqualTo(LocalDate.parse("2026-08-03"));
		assertThat(turn.totalDuration()).isEqualTo(Duration.ofMinutes(34));
		assertThat(turn.operations()).extracting(op -> op.eventType())
			.containsExactly(
				EventType.aircraftUnloading, EventType.aircraftCleaning,
				EventType.aircraftLoading, EventType.departurePreparation);
		assertThat(turn.operations()).extracting(op -> op.duration())
			.containsExactly(Duration.ofMinutes(6), Duration.ofMinutes(4), Duration.ofMinutes(10), Duration.ofMinutes(4));
	}

	@Test
	void producesSameTurnFromOutOfOrderEvents() {
		List<TurnEvent> ordered = completeTurn("EZY8101", "LGW", "2026-08-03T06:02:00");
		List<TurnEvent> shuffled = new ArrayList<>(ordered);
		Collections.reverse(shuffled);

		assertThat(reconstructor.reconstruct(shuffled)).isEqualTo(reconstructor.reconstruct(ordered));
	}

	@Test
	void separatesReusedFlightNumbersOnDifferentDays() {
		List<TurnEvent> events = new ArrayList<>();
		events.addAll(completeTurn("EZY8101", "LGW", "2026-08-04T06:02:00"));
		events.addAll(completeTurn("EZY8101", "LGW", "2026-08-03T06:02:00"));

		List<Turn> turns = reconstructor.reconstruct(events);

		assertThat(turns).extracting(Turn::arrivalDate)
			.containsExactly(LocalDate.parse("2026-08-03"), LocalDate.parse("2026-08-04"));
	}

	@Test
	void separatesSameFlightNumberAtDifferentAirports() {
		List<TurnEvent> events = new ArrayList<>();
		events.addAll(completeTurn("EZY8101", "LGW", "2026-08-03T06:02:00"));
		events.addAll(completeTurn("EZY8101", "MAN", "2026-08-03T06:02:00"));

		assertThat(reconstructor.reconstruct(events)).extracting(Turn::airportCode)
			.containsExactlyInAnyOrder("LGW", "MAN");
	}

	@Test
	void reportsOvernightTurnOnArrivalDate() {
		List<TurnEvent> events = completeTurn("EZY9", "LGW", "2026-08-03T23:50:00");

		Turn turn = reconstructor.reconstruct(events).getFirst();

		assertThat(turn.arrivalDate()).isEqualTo(LocalDate.parse("2026-08-03"));
		assertThat(turn.departureDateTime().toLocalDate()).isEqualTo(LocalDate.parse("2026-08-04"));
		assertThat(turn.totalDuration()).isEqualTo(Duration.ofMinutes(34));
	}

	@Test
	void returnsNoTurnsForNoEvents() {
		assertThat(reconstructor.reconstruct(List.of())).isEmpty();
	}

	@Test
	void failsWhenDepartureIsMissing() {
		List<TurnEvent> events = withoutEvent(
			completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"), EventType.aircraftDeparture, EventState.COMPLETED);

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("EZY1|LGW")
			.hasMessageContaining("missing aircraftDeparture COMPLETED");
	}

	@Test
	void failsWhenOperationCompletionIsMissing() {
		List<TurnEvent> events = withoutEvent(
			completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"), EventType.aircraftCleaning, EventState.COMPLETED);

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("expected 1 aircraftCleaning COMPLETED events but found 0");
	}

	@Test
	void failsWhenOperationStartIsMissing() {
		List<TurnEvent> events = withoutEvent(
			completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"), EventType.aircraftUnloading, EventState.STARTED);

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("expected 1 aircraftUnloading STARTED events but found 0");
	}

	@Test
	void failsWhenArrivalIsMissing() {
		List<TurnEvent> events = withoutEvent(
			completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"), EventType.aircraftArrival, EventState.COMPLETED);

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("expected aircraftArrival COMPLETED first");
	}

	@Test
	void failsWhenOperationIsRepeatedWithDifferentEventIds() {
		List<TurnEvent> events = new ArrayList<>(completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"));
		events.add(event("EZY1", "LGW", EventType.aircraftLoading, EventState.STARTED, "2026-08-03T06:17:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("expected 1 aircraftLoading STARTED events but found 2");
	}

	@Test
	void failsWhenTwoArrivalsOccurBeforeADeparture() {
		List<TurnEvent> events = new ArrayList<>(
			withoutEvent(completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"),
				EventType.aircraftDeparture, EventState.COMPLETED));
		events.add(event("EZY1", "LGW", EventType.aircraftArrival, EventState.COMPLETED, "2026-08-04T06:02:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("second aircraftArrival COMPLETED");
	}

	@Test
	void failsWhenOperationCompletesBeforeItStarts() {
		List<TurnEvent> events = new ArrayList<>(withoutEvent(
			completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"), EventType.aircraftCleaning, EventState.COMPLETED));
		events.add(event("EZY1", "LGW", EventType.aircraftCleaning, EventState.COMPLETED, "2026-08-03T06:10:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("aircraftCleaning completed before it started");
	}

	@Test
	void conflictingDuplicateEventIdsAreRejectedBeforeReconstruction() {
		TurnEvent original = event("EZY1", "LGW", EventType.aircraftArrival, EventState.COMPLETED, "2026-08-03T06:02:00");
		TurnEvent conflicting = new TurnEvent(
			original.eventId(), "EZY1", "LGW", EventType.aircraftArrival, EventState.COMPLETED,
			LocalDateTime.parse("2026-08-03T07:00:00"));

		assertThatThrownBy(() -> new TurnDataParser(new ObjectMapper()).deduplicateByEventId(List.of(original, conflicting)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Conflicting duplicate eventId");
	}

	@Test
	void reconstructsTurnsFromIdenticalDuplicatesAfterDeduplication() {
		List<TurnEvent> events = new ArrayList<>(completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"));
		events.add(events.getFirst());

		List<TurnEvent> deduplicated = new TurnDataParser(new ObjectMapper()).deduplicateByEventId(events);

		assertThat(reconstructor.reconstruct(deduplicated)).hasSize(1);
	}

	@Test
	void ordersTurnsByArrivalThenAirportThenFlight() {
		List<TurnEvent> events = new ArrayList<>();
		events.addAll(completeTurn("EZY2", "MAN", "2026-08-03T06:02:00"));
		events.addAll(completeTurn("EZY1", "MAN", "2026-08-03T06:02:00"));
		events.addAll(completeTurn("EZY3", "LGW", "2026-08-03T06:02:00"));
		events.addAll(completeTurn("EZY4", "BRS", "2026-08-02T23:00:00"));

		assertThat(reconstructor.reconstruct(events))
			.extracting(Turn::flightNumber)
			.containsExactly("EZY4", "EZY3", "EZY1", "EZY2");
	}

	@Test
	void acceptsOverlappingOperationsBecauseOnlyPerOperationOrderIsEnforced() {
		// Cleaning starts (06:05) before unloading completes (06:08). ADR-003 documents that the
		// order between operations is not validated.
		List<TurnEvent> events = lifecycle("EZY1", "LGW", null,
			"2026-08-03T06:00:00", "2026-08-03T06:02:00", "2026-08-03T06:08:00", "2026-08-03T06:05:00",
			"2026-08-03T06:12:00", "2026-08-03T06:13:00", "2026-08-03T06:20:00", "2026-08-03T06:21:00",
			"2026-08-03T06:25:00", "2026-08-03T06:30:00");

		Turn turn = reconstructor.reconstruct(events).getFirst();

		assertThat(turn.operations()).extracting(op -> op.eventType()).containsExactly(
			EventType.aircraftUnloading, EventType.aircraftCleaning,
			EventType.aircraftLoading, EventType.departurePreparation);
		assertThat(turn.operations().get(1).duration()).isEqualTo(Duration.ofMinutes(7));
	}

	@Test
	void allowsZeroLengthOperationsWithIdenticalTimestamps() {
		List<TurnEvent> events = new ArrayList<>(withoutEvent(
			withoutEvent(completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"),
				EventType.aircraftCleaning, EventState.STARTED),
			EventType.aircraftCleaning, EventState.COMPLETED));
		events.add(event("EZY1", "LGW", EventType.aircraftCleaning, EventState.COMPLETED, "2026-08-03T06:11:00"));
		events.add(event("EZY1", "LGW", EventType.aircraftCleaning, EventState.STARTED, "2026-08-03T06:11:00"));

		Turn turn = reconstructor.reconstruct(events).getFirst();

		assertThat(turn.operations().get(1).eventType()).isEqualTo(EventType.aircraftCleaning);
		assertThat(turn.operations().get(1).duration()).isEqualTo(Duration.ZERO);
	}

	@Test
	void allowsDepartureAtSameInstantAsArrival() {
		List<TurnEvent> events = List.of(
			event("EZY1", "LGW", EventType.aircraftArrival, EventState.COMPLETED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.aircraftUnloading, EventState.STARTED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.aircraftUnloading, EventState.COMPLETED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.aircraftCleaning, EventState.STARTED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.aircraftCleaning, EventState.COMPLETED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.aircraftLoading, EventState.STARTED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.aircraftLoading, EventState.COMPLETED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.departurePreparation, EventState.STARTED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.departurePreparation, EventState.COMPLETED, "2026-08-03T06:00:00"),
			event("EZY1", "LGW", EventType.aircraftDeparture, EventState.COMPLETED, "2026-08-03T06:00:00"));

		assertThat(reconstructor.reconstruct(events).getFirst().totalDuration()).isEqualTo(Duration.ZERO);
	}

	@Test
	void failsWhenDepartureOccursBeforeArrival() {
		List<TurnEvent> events = new ArrayList<>(withoutEvent(
			completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"), EventType.aircraftDeparture, EventState.COMPLETED));
		events.add(event("EZY1", "LGW", EventType.aircraftDeparture, EventState.COMPLETED, "2026-08-03T05:00:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("expected aircraftArrival COMPLETED first but got aircraftDeparture COMPLETED");
	}

	@Test
	void failsWhenAnArrivalHasNoOtherEvents() {
		List<TurnEvent> events = List.of(
			event("EZY1", "LGW", EventType.aircraftArrival, EventState.COMPLETED, "2026-08-03T06:02:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("missing aircraftDeparture COMPLETED");
	}

	@Test
	void failsWhenDepartureHasAStartedEvent() {
		List<TurnEvent> events = new ArrayList<>(completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"));
		events.add(event("EZY1", "LGW", EventType.aircraftDeparture, EventState.STARTED, "2026-08-03T06:30:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("expected 0 aircraftDeparture STARTED events but found 1");
	}

	@Test
	void failsWhenAnArrivalEventIsStartedRatherThanCompleted() {
		List<TurnEvent> events = new ArrayList<>(completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"));
		events.add(event("EZY1", "LGW", EventType.aircraftArrival, EventState.STARTED, "2026-08-03T06:03:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("expected 0 aircraftArrival STARTED events but found 1");
	}

	@Test
	void reportsFirstInvalidFlightEvenWhenOthersAreValid() {
		List<TurnEvent> events = new ArrayList<>(completeTurn("EZY1", "LGW", "2026-08-03T06:02:00"));
		events.addAll(withoutEvent(completeTurn("EZY2", "LTN", "2026-08-03T07:00:00"),
			EventType.aircraftDeparture, EventState.COMPLETED));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("EZY2|LTN");
	}

	@Test
	void reconstructsAllTurnsInSuppliedDataset() {
		TurnDataParser parser = new TurnDataParser(new ObjectMapper());
		List<TurnEvent> events = parser.deduplicateByEventId(parser.parseTurnEvents(Path.of("data/turn-events.json")));

		List<Turn> turns = reconstructor.reconstruct(events);

		// 1,415 raw records collapse to 1,400 unique events: 140 complete ten-event turns.
		assertThat(events).hasSize(1400);
		assertThat(turns).hasSize(140);
		assertThat(turns).allSatisfy(turn -> assertThat(turn.operations()).hasSize(4));
	}

	// ---- daylight saving ----

	@Test
	void measuresRealElapsedTimeWhenClocksGoForwardDuringATurn() {
		// UK clocks jump from 01:00 to 02:00 on 2026-03-29. Local readings differ by 90 minutes;
		// 30 real minutes passed (00:50 GMT = 00:50Z, 02:20 BST = 01:20Z).
		List<TurnEvent> events = lifecycle("EZY1", "LGW", null,
			"2026-03-29T00:50:00", "2026-03-29T00:51:00", "2026-03-29T00:55:00", "2026-03-29T00:56:00",
			"2026-03-29T02:05:00", "2026-03-29T02:06:00", "2026-03-29T02:12:00", "2026-03-29T02:13:00",
			"2026-03-29T02:16:00", "2026-03-29T02:20:00");

		Turn turn = reconstructor.reconstruct(events).getFirst();

		assertThat(turn.totalDuration()).isEqualTo(Duration.ofMinutes(30));
		assertThat(turn.operations().get(1).duration()).isEqualTo(Duration.ofMinutes(9));
		assertThat(turn.arrivalDate()).isEqualTo(LocalDate.parse("2026-03-29"));
	}

	@Test
	void measuresRealElapsedTimeWhenClocksGoBackDuringATurn() {
		// UK clocks go back from 02:00 to 01:00 on 2026-10-25. 00:50 BST = 23:50Z, 02:20 GMT = 02:20Z:
		// 150 real minutes although the local readings differ by 90.
		List<TurnEvent> events = lifecycle("EZY1", "LGW", null,
			"2026-10-25T00:50:00", "2026-10-25T00:52:00", "2026-10-25T00:58:00", "2026-10-25T00:59:00",
			"2026-10-25T02:05:00", "2026-10-25T02:06:00", "2026-10-25T02:12:00", "2026-10-25T02:13:00",
			"2026-10-25T02:16:00", "2026-10-25T02:20:00");

		Turn turn = reconstructor.reconstruct(events).getFirst();

		assertThat(turn.totalDuration()).isEqualTo(Duration.ofMinutes(150));
		assertThat(turn.operations().get(1).duration()).isEqualTo(Duration.ofMinutes(126));
	}

	@Test
	void rejectsALocalTimeInsideTheSpringGap() {
		List<TurnEvent> events = lifecycle("EZY1", "LGW", null,
			"2026-03-29T00:50:00", "2026-03-29T00:51:00", "2026-03-29T01:30:00", "2026-03-29T02:05:00",
			"2026-03-29T02:06:00", "2026-03-29T02:07:00", "2026-03-29T02:08:00", "2026-03-29T02:09:00",
			"2026-03-29T02:10:00", "2026-03-29T02:20:00");

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("does not exist")
			.hasMessageContaining("2026-03-29T01:30");
	}

	@Test
	void rejectsAnAmbiguousLocalTimeUnlessTheSourceGivesAnOffset() {
		String[] times = {
			"2026-10-25T00:50:00", "2026-10-25T00:52:00", "2026-10-25T01:30:00", "2026-10-25T02:05:00",
			"2026-10-25T02:06:00", "2026-10-25T02:07:00", "2026-10-25T02:08:00", "2026-10-25T02:09:00",
			"2026-10-25T02:10:00", "2026-10-25T02:20:00"};

		assertThatThrownBy(() -> reconstructor.reconstruct(lifecycle("EZY1", "LGW", null, times)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Ambiguous timestamp");
	}

	@Test
	void anExplicitOffsetOnEveryEventMakesDaylightSavingIrrelevantToTheMaths() {
		// The same turn as an hour-long overlap, but each event states its offset (+01:00 then Z).
		ZoneOffset bst = ZoneOffset.ofHours(1);
		List<TurnEvent> events = new ArrayList<>();
		events.add(event("EZY1", "LGW", EventType.aircraftArrival, EventState.COMPLETED, "2026-10-25T01:10:00", bst));
		events.add(event("EZY1", "LGW", EventType.aircraftUnloading, EventState.STARTED, "2026-10-25T01:12:00", bst));
		events.add(event("EZY1", "LGW", EventType.aircraftUnloading, EventState.COMPLETED, "2026-10-25T01:50:00", bst));
		events.add(event("EZY1", "LGW", EventType.aircraftCleaning, EventState.STARTED, "2026-10-25T01:10:00", ZoneOffset.UTC));
		events.add(event("EZY1", "LGW", EventType.aircraftCleaning, EventState.COMPLETED, "2026-10-25T01:20:00", ZoneOffset.UTC));
		events.add(event("EZY1", "LGW", EventType.aircraftLoading, EventState.STARTED, "2026-10-25T01:21:00", ZoneOffset.UTC));
		events.add(event("EZY1", "LGW", EventType.aircraftLoading, EventState.COMPLETED, "2026-10-25T01:30:00", ZoneOffset.UTC));
		events.add(event("EZY1", "LGW", EventType.departurePreparation, EventState.STARTED, "2026-10-25T01:31:00", ZoneOffset.UTC));
		events.add(event("EZY1", "LGW", EventType.departurePreparation, EventState.COMPLETED, "2026-10-25T01:35:00", ZoneOffset.UTC));
		events.add(event("EZY1", "LGW", EventType.aircraftDeparture, EventState.COMPLETED, "2026-10-25T01:40:00", ZoneOffset.UTC));

		Turn turn = reconstructor.reconstruct(events).getFirst();

		// arrival 01:10+01:00 = 00:10Z; departure 01:40Z -> 90 minutes; cleaning starts at 01:10Z (cleaning
		// started after unloading finished at 00:50Z, i.e. 20 real minutes later).
		assertThat(turn.totalDuration()).isEqualTo(Duration.ofMinutes(90));
		assertThat(turn.operations().getFirst().duration()).isEqualTo(Duration.ofMinutes(38));
		assertThat(turn.arrivalDateTime().toLocalDateTime()).isEqualTo(LocalDateTime.parse("2026-10-25T01:10:00"));
		assertThat(turn.departureDateTime().toLocalDateTime()).isEqualTo(LocalDateTime.parse("2026-10-25T01:40:00"));
	}

	@Test
	void ordersEventsByRealTimeWhenOffsetsAreMixed() {
		// Written order would put 01:10Z-style readings before 00:50+01:00, but real time decides.
		ZoneOffset bst = ZoneOffset.ofHours(1);
		List<TurnEvent> events = new ArrayList<>(lifecycle("EZY1", "LGW", bst,
			"2026-08-03T07:00:00", "2026-08-03T07:02:00", "2026-08-03T07:08:00", "2026-08-03T07:09:00",
			"2026-08-03T07:13:00", "2026-08-03T07:14:00", "2026-08-03T07:24:00", "2026-08-03T07:25:00",
			"2026-08-03T07:29:00", "2026-08-03T07:34:00"));
		Collections.shuffle(events, new java.util.Random(7));

		assertThat(reconstructor.reconstruct(events).getFirst().totalDuration()).isEqualTo(Duration.ofMinutes(34));
	}

	@Test
	void airportsInDifferentZonesAreEachMeasuredInTheirOwnZone() {
		List<TurnEvent> events = new ArrayList<>();
		events.addAll(lifecycle("EZY1", "LGW", null, summerTimes("2026-08-03T06:00:00")));
		events.addAll(lifecycle("EZY2", "AMS", null, summerTimes("2026-08-03T06:00:00")));

		List<Turn> turns = reconstructor.reconstruct(events);

		// Same local clock reading, one hour apart in real time: Amsterdam (UTC+2) is earlier.
		assertThat(turns).extracting(Turn::airportCode).containsExactly("AMS", "LGW");
		assertThat(turns).extracting(Turn::totalDuration).containsOnly(Duration.ofMinutes(34));
	}

	@Test
	void failsWhenAnAirportHasNoConfiguredZone() {
		List<TurnEvent> events = lifecycle("EZY1", "XXX", null, summerTimes("2026-08-03T06:00:00"));

		assertThatThrownBy(() -> reconstructor.reconstruct(events))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("No time zone configured for airport 'XXX'");
	}

	private static String[] summerTimes(String arrival) {
		LocalDateTime t = LocalDateTime.parse(arrival);
		int[] offsets = {0, 2, 8, 9, 13, 14, 24, 25, 29, 34};
		String[] times = new String[offsets.length];
		for (int i = 0; i < offsets.length; i++) {
			times[i] = t.plusMinutes(offsets[i]).toString();
		}
		return times;
	}

	/** A full lifecycle from ten timestamps in event order: arrival, then each operation's start/complete, then departure. */
	private List<TurnEvent> lifecycle(String flight, String airport, ZoneOffset offset, String... times) {
		EventType[] types = {
			EventType.aircraftArrival,
			EventType.aircraftUnloading, EventType.aircraftUnloading,
			EventType.aircraftCleaning, EventType.aircraftCleaning,
			EventType.aircraftLoading, EventType.aircraftLoading,
			EventType.departurePreparation, EventType.departurePreparation,
			EventType.aircraftDeparture};
		EventState[] states = {
			EventState.COMPLETED,
			EventState.STARTED, EventState.COMPLETED,
			EventState.STARTED, EventState.COMPLETED,
			EventState.STARTED, EventState.COMPLETED,
			EventState.STARTED, EventState.COMPLETED,
			EventState.COMPLETED};
		List<TurnEvent> events = new ArrayList<>();
		for (int i = 0; i < times.length; i++) {
			events.add(event(flight, airport, types[i], states[i], times[i], offset));
		}
		return events;
	}

	private TurnEvent event(String flight, String airport, EventType type, EventState state, String at, ZoneOffset offset) {
		return new TurnEvent("evt-" + (++sequence), flight, airport, type, state, LocalDateTime.parse(at), offset);
	}

	private List<TurnEvent> completeTurn(String flight, String airport, String arrival) {
		LocalDateTime t = LocalDateTime.parse(arrival);
		return List.of(
			event(flight, airport, EventType.aircraftArrival, EventState.COMPLETED, t),
			event(flight, airport, EventType.aircraftUnloading, EventState.STARTED, t.plusMinutes(2)),
			event(flight, airport, EventType.aircraftUnloading, EventState.COMPLETED, t.plusMinutes(8)),
			event(flight, airport, EventType.aircraftCleaning, EventState.STARTED, t.plusMinutes(9)),
			event(flight, airport, EventType.aircraftCleaning, EventState.COMPLETED, t.plusMinutes(13)),
			event(flight, airport, EventType.aircraftLoading, EventState.STARTED, t.plusMinutes(14)),
			event(flight, airport, EventType.aircraftLoading, EventState.COMPLETED, t.plusMinutes(24)),
			event(flight, airport, EventType.departurePreparation, EventState.STARTED, t.plusMinutes(25)),
			event(flight, airport, EventType.departurePreparation, EventState.COMPLETED, t.plusMinutes(29)),
			event(flight, airport, EventType.aircraftDeparture, EventState.COMPLETED, t.plusMinutes(34)));
	}

	private List<TurnEvent> withoutEvent(List<TurnEvent> events, EventType type, EventState state) {
		return events.stream().filter(e -> !(e.eventType() == type && e.state() == state)).toList();
	}

	private TurnEvent event(String flight, String airport, EventType type, EventState state, String at) {
		return event(flight, airport, type, state, LocalDateTime.parse(at));
	}

	private TurnEvent event(String flight, String airport, EventType type, EventState state, LocalDateTime at) {
		return new TurnEvent("evt-" + (++sequence), flight, airport, type, state, at);
	}
}
