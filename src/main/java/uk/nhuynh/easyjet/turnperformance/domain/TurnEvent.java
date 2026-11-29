package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

import java.time.LocalDateTime;

public record TurnEvent(
	String eventId,
	String flightNumber,
	String airportCode,
	EventType eventType,
	EventState state,
	LocalDateTime eventDateTime
) {
}
