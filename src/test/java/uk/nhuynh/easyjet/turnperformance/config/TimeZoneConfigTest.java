package uk.nhuynh.easyjet.turnperformance.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.ZoneId;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import uk.nhuynh.easyjet.turnperformance.domain.AirportTimeZones;

@SpringBootTest
class TimeZoneConfigTest {

	@Autowired
	private AirportTimeZones configured;

	@Test
	void productionConfigurationDefinesAZoneForEveryAirport() {
		assertThat(configured.zoneFor("LGW")).isEqualTo(ZoneId.of("Europe/London"));
		assertThat(configured.zoneFor("LTN")).isEqualTo(ZoneId.of("Europe/London"));
		assertThat(configured.zoneFor("MAN")).isEqualTo(ZoneId.of("Europe/London"));
		assertThat(configured.zoneFor("BRS")).isEqualTo(ZoneId.of("Europe/London"));
		assertThat(configured.zoneFor("AMS")).isEqualTo(ZoneId.of("Europe/Amsterdam"));
	}

	@Test
	void anInvalidZoneIdFailsWithAnActionableMessage() {
		AppProperties properties = new AppProperties();
		properties.getAirports().setTimeZones(Map.of("LGW", "Mars/Olympus"));

		assertThatThrownBy(() -> new TimeZoneConfig().airportTimeZones(properties))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Invalid time zone 'Mars/Olympus' for airport 'LGW'")
			.hasMessageContaining("IANA");
	}

	@Test
	void zoneIdsAreTrimmed() {
		AppProperties properties = new AppProperties();
		properties.getAirports().setTimeZones(Map.of("LGW", " Europe/London "));

		assertThat(new TimeZoneConfig().airportTimeZones(properties).zoneFor("LGW"))
			.isEqualTo(ZoneId.of("Europe/London"));
	}
}
