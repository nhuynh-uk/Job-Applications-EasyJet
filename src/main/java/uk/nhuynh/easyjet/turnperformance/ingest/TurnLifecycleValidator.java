package uk.nhuynh.easyjet.turnperformance.ingest;

import module java.base;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import uk.nhuynh.easyjet.turnperformance.domain.AirportTimeZones;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;
import uk.nhuynh.easyjet.turnperformance.domain.performance.TurnReconstructor;

/**
 * Startup validation: every airport must have a time zone, every event must reference a
 * known airport, and every flight's events must reconstruct into complete turns. The
 * lifecycle and timestamp rules live in {@link TurnReconstructor} so loading and
 * reconstruction can never disagree.
 */
@Component
public class TurnLifecycleValidator {

	private final AirportTimeZones airportTimeZones;
	private final TurnReconstructor turnReconstructor;

	public TurnLifecycleValidator(AirportTimeZones airportTimeZones) {
		this.airportTimeZones = airportTimeZones;
		this.turnReconstructor = new TurnReconstructor(airportTimeZones);
	}

	public void validate(List<TurnEvent> events, Set<String> knownAirports) {
		for (String airportCode : knownAirports) {
			airportTimeZones.zoneFor(airportCode);
		}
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
