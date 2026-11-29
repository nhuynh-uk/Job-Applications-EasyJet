package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import java.util.List;
import java.util.Map;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

public record LoadedTurnData(
	Map<String, AirportSla> airportSlas,
	List<TurnEvent> events
) {
}
