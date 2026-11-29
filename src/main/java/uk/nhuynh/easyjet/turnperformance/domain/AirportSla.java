package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

public record AirportSla(
	String airportCode,
	int targetTurnMinutes
) {
}
