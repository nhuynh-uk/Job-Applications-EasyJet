package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import uk.nhuynh.easyjet.turnperformance.domain.AirportTimeZones;

@Configuration
public class TimeZoneConfig {

	@Bean
	public AirportTimeZones airportTimeZones(AppProperties properties) {
		Map<String, ZoneId> zones = new LinkedHashMap<>();
		properties.getAirports().getTimeZones().forEach((airportCode, zoneId) -> {
			try {
				zones.put(airportCode, ZoneId.of(zoneId.trim()));
			} catch (DateTimeException exception) {
				throw new IllegalStateException(
					"Invalid time zone '" + zoneId + "' for airport '" + airportCode
						+ "' in app.airports.time-zones (expected an IANA id such as Europe/London)",
					exception
				);
			}
		});
		return AirportTimeZones.of(zones);
	}
}
