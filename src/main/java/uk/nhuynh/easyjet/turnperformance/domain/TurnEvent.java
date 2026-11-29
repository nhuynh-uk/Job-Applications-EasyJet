package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * One source event.
 *
 * @param eventDateTime the timestamp as written in the source
 * @param offset        the UTC offset written in the source, or {@code null} when the
 *                      timestamp is airport-local with no offset (the contract's normal case)
 */
public record TurnEvent(
	String eventId,
	String flightNumber,
	String airportCode,
	EventType eventType,
	EventState state,
	LocalDateTime eventDateTime,
	ZoneOffset offset
) {

	/** An event with an airport-local timestamp and no offset. */
	public TurnEvent(
		String eventId,
		String flightNumber,
		String airportCode,
		EventType eventType,
		EventState state,
		LocalDateTime eventDateTime
	) {
		this(eventId, flightNumber, airportCode, eventType, state, eventDateTime, null);
	}
}
