package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

/**
 * The validated source data, created once at startup.
 *
 * @param airportSlas   SLA per airport code, in source-file order
 * @param events        unique events (identical repeats collapsed)
 * @param rawEventCount records in the source file before repeats were collapsed
 */
public record LoadedTurnData(
	Map<String, AirportSla> airportSlas,
	List<TurnEvent> events,
	int rawEventCount
) {

	public LoadedTurnData {
		airportSlas = Collections.unmodifiableMap(new LinkedHashMap<>(airportSlas));
		events = List.copyOf(events);
	}

	public int collapsedDuplicateCount() {
		return rawEventCount - events.size();
	}
}
