package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

@Component
public class TurnLifecycleValidator {

	public void validate(List<TurnEvent> events, Set<String> knownAirports) {
		validateAirports(events, knownAirports);

		Map<String, List<TurnEvent>> byFlightAndAirport = new LinkedHashMap<>();
		for (TurnEvent event : events) {
			String key = event.flightNumber() + "|" + event.airportCode();
			byFlightAndAirport.computeIfAbsent(key, unused -> new ArrayList<>()).add(event);
		}

		for (Map.Entry<String, List<TurnEvent>> entry : byFlightAndAirport.entrySet()) {
			List<TurnEvent> sorted = entry.getValue().stream()
				.sorted(Comparator.comparing(TurnEvent::eventDateTime))
				.toList();
			validateFlightAirportLifecycle(entry.getKey(), sorted);
		}
	}

	private void validateAirports(List<TurnEvent> events, Set<String> knownAirports) {
		for (TurnEvent event : events) {
			if (!knownAirports.contains(event.airportCode())) {
				throw new IllegalStateException(
					"Unknown airport code '" + event.airportCode() + "' for eventId '" + event.eventId() + "'"
				);
			}
		}
	}

	private void validateFlightAirportLifecycle(String key, List<TurnEvent> sortedEvents) {
		List<TurnEvent> currentTurn = new ArrayList<>();
		for (TurnEvent event : sortedEvents) {
			if (currentTurn.isEmpty()) {
				if (isArrivalCompleted(event)) {
					currentTurn.add(event);
					continue;
				}
				throw new IllegalStateException(
					"Invalid lifecycle for " + key + ": expected aircraftArrival COMPLETED first but got "
						+ event.eventType() + " " + event.state() + " (eventId " + event.eventId() + ")"
				);
			}

			currentTurn.add(event);

			if (isArrivalCompleted(event) && currentTurn.size() > 1) {
				throw new IllegalStateException(
					"Invalid lifecycle for " + key + ": encountered a second aircraftArrival COMPLETED before "
						+ "aircraftDeparture COMPLETED in turn starting at " + currentTurn.getFirst().eventDateTime()
				);
			}

			if (isDepartureCompleted(event)) {
				validateSingleTurn(key, currentTurn);
				currentTurn = new ArrayList<>();
			}
		}

		if (!currentTurn.isEmpty()) {
			throw new IllegalStateException(
				"Invalid lifecycle for " + key + ": missing aircraftDeparture COMPLETED for turn starting at "
					+ currentTurn.getFirst().eventDateTime()
			);
		}
	}

	private void validateSingleTurn(String key, List<TurnEvent> turnEvents) {
		Map<EventType, Map<EventState, Integer>> counts = new EnumMap<>(EventType.class);
		for (EventType eventType : EventType.values()) {
			Map<EventState, Integer> stateCounts = new EnumMap<>(EventState.class);
			stateCounts.put(EventState.STARTED, 0);
			stateCounts.put(EventState.COMPLETED, 0);
			counts.put(eventType, stateCounts);
		}
		for (TurnEvent event : turnEvents) {
			Map<EventState, Integer> stateCounts = counts.get(event.eventType());
			stateCounts.put(event.state(), stateCounts.get(event.state()) + 1);
		}

		requireCount(key, turnEvents, counts, EventType.aircraftArrival, EventState.COMPLETED, 1);
		requireCount(key, turnEvents, counts, EventType.aircraftArrival, EventState.STARTED, 0);
		requireCount(key, turnEvents, counts, EventType.aircraftDeparture, EventState.COMPLETED, 1);
		requireCount(key, turnEvents, counts, EventType.aircraftDeparture, EventState.STARTED, 0);

		for (EventType operation : List.of(
			EventType.aircraftUnloading,
			EventType.aircraftCleaning,
			EventType.aircraftLoading,
			EventType.departurePreparation
		)) {
			requireCount(key, turnEvents, counts, operation, EventState.STARTED, 1);
			requireCount(key, turnEvents, counts, operation, EventState.COMPLETED, 1);
			validateOperationOrder(key, turnEvents, operation);
		}

		LocalDateTime arrival = eventDateTime(turnEvents, EventType.aircraftArrival, EventState.COMPLETED);
		LocalDateTime departure = eventDateTime(turnEvents, EventType.aircraftDeparture, EventState.COMPLETED);
		if (departure.isBefore(arrival)) {
			throw new IllegalStateException(
				"Invalid lifecycle for " + key + ": departure before arrival (arrival=" + arrival
					+ ", departure=" + departure + ")"
			);
		}
	}

	private void validateOperationOrder(String key, List<TurnEvent> turnEvents, EventType operation) {
		LocalDateTime startedAt = eventDateTime(turnEvents, operation, EventState.STARTED);
		LocalDateTime completedAt = eventDateTime(turnEvents, operation, EventState.COMPLETED);
		if (completedAt.isBefore(startedAt)) {
			throw new IllegalStateException(
				"Invalid lifecycle for " + key + ": " + operation + " completed before it started (started="
					+ startedAt + ", completed=" + completedAt + ")"
			);
		}
	}

	private void requireCount(
		String key,
		List<TurnEvent> turnEvents,
		Map<EventType, Map<EventState, Integer>> counts,
		EventType eventType,
		EventState state,
		int expected
	) {
		int actual = counts.get(eventType).get(state);
		if (actual != expected) {
			throw new IllegalStateException(
				"Invalid lifecycle for " + key + ": expected " + expected + " " + eventType + " " + state
					+ " events but found " + actual + " in turn starting at " + turnEvents.getFirst().eventDateTime()
			);
		}
	}

	private LocalDateTime eventDateTime(List<TurnEvent> turnEvents, EventType eventType, EventState state) {
		return turnEvents.stream()
			.filter(event -> event.eventType() == eventType && event.state() == state)
			.findFirst()
			.orElseThrow()
			.eventDateTime();
	}

	private boolean isArrivalCompleted(TurnEvent event) {
		return event.eventType() == EventType.aircraftArrival && event.state() == EventState.COMPLETED;
	}

	private boolean isDepartureCompleted(TurnEvent event) {
		return event.eventType() == EventType.aircraftDeparture && event.state() == EventState.COMPLETED;
	}
}
