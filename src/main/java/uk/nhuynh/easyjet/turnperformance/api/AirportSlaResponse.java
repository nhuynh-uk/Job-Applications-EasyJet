package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;

public record AirportSlaResponse(String airportCode, int targetTurnMinutes) {

	static AirportSlaResponse from(AirportSla sla) {
		return new AirportSlaResponse(sla.airportCode(), sla.targetTurnMinutes());
	}
}
