package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A reconstructed aircraft turn. Durations are exact; rounding is applied only
 * when results are exposed (see ADR-001).
 *
 * @param arrivalDateTime   local time of the completed aircraftArrival event
 * @param departureDateTime local time of the completed aircraftDeparture event
 * @param operations        in lifecycle order: unloading, cleaning, loading, departure preparation
 */
public record Turn(
	String flightNumber,
	String airportCode,
	LocalDateTime arrivalDateTime,
	LocalDateTime departureDateTime,
	List<TurnOperation> operations
) {

	public Turn {
		operations = List.copyOf(operations);
	}

	/** The reporting date: local date of the completed arrival. */
	public LocalDate arrivalDate() {
		return arrivalDateTime.toLocalDate();
	}

	public Duration totalDuration() {
		return Duration.between(arrivalDateTime, departureDateTime);
	}
}
