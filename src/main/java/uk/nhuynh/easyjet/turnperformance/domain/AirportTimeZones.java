package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

/**
 * The time zone of each airport, and the one place where a source timestamp becomes an
 * absolute moment in time (ADR-001).
 *
 * <p>The supplied events carry airport-local times with no offset. Elapsed time between
 * two local clock readings is wrong across a daylight-saving change, so every event is
 * resolved to a {@link ZonedDateTime} in its airport's zone and durations are computed
 * on the underlying instants (equivalent to doing the arithmetic in UTC).
 *
 * <p>Two local times cannot be resolved without guessing, so they are rejected rather
 * than guessed: a time that never happened (inside the spring "gap") and a time that
 * happened twice (inside the autumn "overlap"). A source that supplies an explicit offset
 * removes the ambiguity, and that offset is then authoritative.
 */
public final class AirportTimeZones {

	private final Map<String, ZoneId> zones;

	private AirportTimeZones(Map<String, ZoneId> zones) {
		this.zones = zones;
	}

	public static AirportTimeZones of(Map<String, ZoneId> zones) {
		return new AirportTimeZones(Map.copyOf(zones));
	}

	/** @throws IllegalStateException if no zone is configured for the airport */
	public ZoneId zoneFor(String airportCode) {
		ZoneId zone = zones.get(airportCode);
		if (zone == null) {
			throw new IllegalStateException(
				"No time zone configured for airport '" + airportCode
					+ "' (set app.airports.time-zones[" + airportCode + "])"
			);
		}
		return zone;
	}

	/**
	 * Resolve an event's timestamp in its airport's zone.
	 *
	 * @throws IllegalStateException if the local time does not exist or is ambiguous in the zone
	 */
	public ZonedDateTime toZoned(TurnEvent event) {
		ZoneId zone = zoneFor(event.airportCode());
		LocalDateTime local = event.eventDateTime();

		if (event.offset() != null) {
			return ZonedDateTime.ofInstant(local.toInstant(event.offset()), zone);
		}

		List<ZoneOffset> validOffsets = zone.getRules().getValidOffsets(local);
		if (validOffsets.size() == 1) {
			return ZonedDateTime.ofLocal(local, zone, validOffsets.getFirst());
		}
		String where = "eventId '" + event.eventId() + "' (flight " + event.flightNumber() + " at "
			+ event.airportCode() + "): local time " + local + " in " + zone;
		if (validOffsets.isEmpty()) {
			throw new IllegalStateException(
				"Invalid timestamp for " + where + " does not exist because the clocks go forward then"
			);
		}
		throw new IllegalStateException(
			"Ambiguous timestamp for " + where + " occurs twice (offsets " + validOffsets.get(0) + " and "
				+ validOffsets.get(1) + ") because the clocks go back; the source must include an offset"
		);
	}
}
