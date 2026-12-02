package uk.nhuynh.easyjet.turnperformance.domain.performance;

import module java.base;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import uk.nhuynh.easyjet.turnperformance.domain.AirportTimeZones;
import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;
import uk.nhuynh.easyjet.turnperformance.domain.TurnOperation;

/**
 * Groups already-deduplicated events into turns (ADR-003).
 *
 * <p>Every event is first resolved to a moment in time in its airport's zone, so ordering
 * and durations are correct across daylight-saving changes. Events for one flight at one
 * airport are then ordered and split into turns at each completed {@code aircraftDeparture},
 * so a flight number reused on later days yields separate turns. Input order is irrelevant.
 * Malformed or incomplete lifecycles are never skipped: they raise
 * {@link IllegalStateException} naming the flight, airport and the broken rule.
 */
public class TurnReconstructor {

	static final List<EventType> OPERATIONS = List.of(
		EventType.aircraftUnloading,
		EventType.aircraftCleaning,
		EventType.aircraftLoading,
		EventType.departurePreparation
	);

	private static final Comparator<TimedEvent> CHRONOLOGICAL = Comparator
		.comparing((TimedEvent timed) -> timed.at().toInstant())
		.thenComparing(timed -> timed.event().eventType())
		.thenComparing(timed -> timed.event().state());

	private final AirportTimeZones zones;

	public TurnReconstructor(AirportTimeZones zones) {
		this.zones = zones;
	}

	/** An event paired with its resolved moment in time. */
	private record TimedEvent(TurnEvent event, ZonedDateTime at) {
	}

	/**
	 * @return turns ordered by arrival time, then airport and flight number
	 * @throws IllegalStateException if any lifecycle is incomplete or inconsistent, or a
	 *                               timestamp does not exist or is ambiguous in its airport's zone
	 */
	public List<Turn> reconstruct(List<TurnEvent> events) {
		Map<String, List<TimedEvent>> byFlightAndAirport = new LinkedHashMap<>();
		for (TurnEvent event : events) {
			String key = event.flightNumber() + "|" + event.airportCode();
			byFlightAndAirport
				.computeIfAbsent(key, unused -> new ArrayList<>())
				.add(new TimedEvent(event, zones.toZoned(event)));
		}

		List<Turn> turns = new ArrayList<>();
		for (Map.Entry<String, List<TimedEvent>> entry : byFlightAndAirport.entrySet()) {
			List<TimedEvent> sorted = entry.getValue().stream().sorted(CHRONOLOGICAL).toList();
			turns.addAll(reconstructFlightAtAirport(entry.getKey(), sorted));
		}
		return turns.stream()
			.sorted(Comparator.comparing((Turn turn) -> turn.arrivalDateTime().toInstant())
				.thenComparing(Turn::airportCode)
				.thenComparing(Turn::flightNumber))
			.toList();
	}

	private List<Turn> reconstructFlightAtAirport(String key, List<TimedEvent> sortedEvents) {
		List<Turn> turns = new ArrayList<>();
		List<TimedEvent> currentTurn = new ArrayList<>();
		for (TimedEvent timed : sortedEvents) {
			TurnEvent event = timed.event();
			if (currentTurn.isEmpty()) {
				if (!isArrivalCompleted(event)) {
					throw new IllegalStateException(
						"Invalid lifecycle for " + key + ": expected aircraftArrival COMPLETED first but got "
							+ event.eventType() + " " + event.state() + " (eventId " + event.eventId() + ")"
					);
				}
				currentTurn.add(timed);
				continue;
			}

			currentTurn.add(timed);

			if (isArrivalCompleted(event)) {
				throw new IllegalStateException(
					"Invalid lifecycle for " + key + ": encountered a second aircraftArrival COMPLETED before "
						+ "aircraftDeparture COMPLETED in turn starting at " + currentTurn.getFirst().at()
				);
			}

			if (isDepartureCompleted(event)) {
				turns.add(buildTurn(key, currentTurn));
				currentTurn = new ArrayList<>();
			}
		}

		if (!currentTurn.isEmpty()) {
			throw new IllegalStateException(
				"Invalid lifecycle for " + key + ": missing aircraftDeparture COMPLETED for turn starting at "
					+ currentTurn.getFirst().at()
			);
		}
		return turns;
	}

	private Turn buildTurn(String key, List<TimedEvent> turnEvents) {
		Map<EventType, Map<EventState, Integer>> counts = new EnumMap<>(EventType.class);
		for (EventType eventType : EventType.values()) {
			Map<EventState, Integer> stateCounts = new EnumMap<>(EventState.class);
			stateCounts.put(EventState.STARTED, 0);
			stateCounts.put(EventState.COMPLETED, 0);
			counts.put(eventType, stateCounts);
		}
		for (TimedEvent timed : turnEvents) {
			counts.get(timed.event().eventType()).merge(timed.event().state(), 1, Integer::sum);
		}

		requireCount(key, turnEvents, counts, EventType.aircraftArrival, EventState.COMPLETED, 1);
		requireCount(key, turnEvents, counts, EventType.aircraftArrival, EventState.STARTED, 0);
		requireCount(key, turnEvents, counts, EventType.aircraftDeparture, EventState.COMPLETED, 1);
		requireCount(key, turnEvents, counts, EventType.aircraftDeparture, EventState.STARTED, 0);

		List<TurnOperation> operations = new ArrayList<>();
		for (EventType operation : OPERATIONS) {
			requireCount(key, turnEvents, counts, operation, EventState.STARTED, 1);
			requireCount(key, turnEvents, counts, operation, EventState.COMPLETED, 1);
			ZonedDateTime startedAt = timeOf(turnEvents, operation, EventState.STARTED);
			ZonedDateTime completedAt = timeOf(turnEvents, operation, EventState.COMPLETED);
			if (completedAt.isBefore(startedAt)) {
				throw new IllegalStateException(
					"Invalid lifecycle for " + key + ": " + operation + " completed before it started (started="
						+ startedAt + ", completed=" + completedAt + ")"
				);
			}
			operations.add(new TurnOperation(operation, startedAt, completedAt));
		}

		// Events are sorted by instant, so departure can never precede arrival here.
		ZonedDateTime arrival = timeOf(turnEvents, EventType.aircraftArrival, EventState.COMPLETED);
		ZonedDateTime departure = timeOf(turnEvents, EventType.aircraftDeparture, EventState.COMPLETED);

		TurnEvent first = turnEvents.getFirst().event();
		return new Turn(first.flightNumber(), first.airportCode(), arrival, departure, operations);
	}

	private void requireCount(
		String key,
		List<TimedEvent> turnEvents,
		Map<EventType, Map<EventState, Integer>> counts,
		EventType eventType,
		EventState state,
		int expected
	) {
		int actual = counts.get(eventType).get(state);
		if (actual != expected) {
			throw new IllegalStateException(
				"Invalid lifecycle for " + key + ": expected " + expected + " " + eventType + " " + state
					+ " events but found " + actual + " in turn starting at " + turnEvents.getFirst().at()
			);
		}
	}

	private ZonedDateTime timeOf(List<TimedEvent> turnEvents, EventType eventType, EventState state) {
		return turnEvents.stream()
			.filter(timed -> timed.event().eventType() == eventType && timed.event().state() == state)
			.findFirst()
			.orElseThrow()
			.at();
	}

	private boolean isArrivalCompleted(TurnEvent event) {
		return event.eventType() == EventType.aircraftArrival && event.state() == EventState.COMPLETED;
	}

	private boolean isDepartureCompleted(TurnEvent event) {
		return event.eventType() == EventType.aircraftDeparture && event.state() == EventState.COMPLETED;
	}
}
