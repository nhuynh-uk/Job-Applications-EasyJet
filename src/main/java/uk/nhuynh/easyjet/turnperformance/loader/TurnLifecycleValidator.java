package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;
import uk.nhuynh.easyjet.turnperformance.service.TurnReconstructor;

/**
 * Startup validation: every event must reference a known airport and every flight's
 * events must reconstruct into complete turns. The lifecycle rules live in
 * {@link TurnReconstructor} so loading and reconstruction can never disagree.
 */
@Component
public class TurnLifecycleValidator {

	private final TurnReconstructor turnReconstructor = new TurnReconstructor();

	public void validate(List<TurnEvent> events, Set<String> knownAirports) {
		for (TurnEvent event : events) {
			if (!knownAirports.contains(event.airportCode())) {
				throw new IllegalStateException(
					"Unknown airport code '" + event.airportCode() + "' for eventId '" + event.eventId() + "'"
				);
			}
		}
		turnReconstructor.reconstruct(events);
	}
}
