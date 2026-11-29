package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * A reconstructed aircraft turn. Times are in the airport's zone; durations are exact
 * elapsed time between the underlying instants (so correct across daylight-saving changes)
 * and rounding is applied only when results are exposed (see ADR-001).
 *
 * @param arrivalDateTime   completed aircraftArrival, in the airport's zone
 * @param departureDateTime completed aircraftDeparture, in the airport's zone
 * @param operations        in lifecycle order: unloading, cleaning, loading, departure preparation
 */
public record Turn(
	String flightNumber,
	String airportCode,
	ZonedDateTime arrivalDateTime,
	ZonedDateTime departureDateTime,
	List<TurnOperation> operations
) {

	public Turn {
		operations = List.copyOf(operations);
	}

	/** The reporting date: the airport-local date of the completed arrival. */
	public LocalDate arrivalDate() {
		return arrivalDateTime.toLocalDate();
	}

	public Duration totalDuration() {
		return Duration.between(arrivalDateTime, departureDateTime);
	}
}
