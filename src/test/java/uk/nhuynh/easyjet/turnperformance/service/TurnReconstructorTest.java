package uk.nhuynh.easyjet.turnperformance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;
import uk.nhuynh.easyjet.turnperformance.loader.TurnDataParser;

class TurnReconstructorTest {

	private final TurnReconstructor reconstructor = new TurnReconstructor();
	private int sequence;

	@Test
	void reconstructsCompleteTurnWithOperationDurations() {
		List<Turn> turns = reconstructor.reconstruct(completeTurn("EZY8101", "LGW", "2026-08-03T06:02:00"));

		assertThat(turns).hasSize(1);
		Turn turn = turns.getFirst();
		assertThat(turn.flightNumber()).isEqualTo("EZY8101");
		assertThat(turn.airportCode()).isEqualTo("LGW");
		assertThat(turn.arrivalDateTime()).isEqualTo(LocalDateTime.parse("2026-08-03T06:02:00"));
		assertThat(turn.departureDateTime()).isEqualTo(LocalDateTime.parse("2026-08-03T06:36:00"));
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
