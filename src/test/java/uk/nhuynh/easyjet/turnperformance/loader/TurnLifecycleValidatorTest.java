package uk.nhuynh.easyjet.turnperformance.loader;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

class TurnLifecycleValidatorTest {

	private final TurnLifecycleValidator validator = new TurnLifecycleValidator();

	@Test
	void acceptsEmptyEventList() {
		assertThatCode(() -> validator.validate(List.of(), Set.of("LGW"))).doesNotThrowAnyException();
	}

	@Test
	void acceptsCompleteTurnAtKnownAirport() {
		assertThatCode(() -> validator.validate(completeTurn("LGW"), Set.of("LGW"))).doesNotThrowAnyException();
	}

	@Test
	void rejectsUnknownAirportCodeNamingTheEvent() {
		assertThatThrownBy(() -> validator.validate(completeTurn("XXX"), Set.of("LGW")))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Unknown airport code 'XXX'")
			.hasMessageContaining("eventId 'evt-0'");
	}

	@Test
	void rejectsIncompleteLifecycleViaTurnReconstruction() {
		List<TurnEvent> events = new ArrayList<>(completeTurn("LGW"));
		events.removeLast();

		assertThatThrownBy(() -> validator.validate(events, Set.of("LGW")))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Invalid lifecycle for EZY1|LGW")
			.hasMessageContaining("missing aircraftDeparture COMPLETED");
	}

	private List<TurnEvent> completeTurn(String airport) {
		LocalDateTime t = LocalDateTime.parse("2026-08-03T06:00:00");
		List<TurnEvent> events = new ArrayList<>();
		events.add(event(events, airport, EventType.aircraftArrival, EventState.COMPLETED, t));
		int minute = 1;
		for (EventType op : List.of(EventType.aircraftUnloading, EventType.aircraftCleaning,
			EventType.aircraftLoading, EventType.departurePreparation)) {
			events.add(event(events, airport, op, EventState.STARTED, t.plusMinutes(minute++)));
			events.add(event(events, airport, op, EventState.COMPLETED, t.plusMinutes(minute++)));
		}
		events.add(event(events, airport, EventType.aircraftDeparture, EventState.COMPLETED, t.plusMinutes(minute)));
		return events;
	}

	private TurnEvent event(List<TurnEvent> existing, String airport, EventType type, EventState state, LocalDateTime at) {
		return new TurnEvent("evt-" + existing.size(), "EZY1", airport, type, state, at);
	}
}
