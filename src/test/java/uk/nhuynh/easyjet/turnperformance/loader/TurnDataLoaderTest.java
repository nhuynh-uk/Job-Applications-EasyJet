package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.config.AppProperties;
import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

class TurnDataLoaderTest {

	@TempDir
	Path tempDir;

	@Test
	void shouldFailWhenDataRequestedBeforeStartupLoad() {
		AppProperties appProperties = new AppProperties();
		TurnDataLoader loader = new TurnDataLoader(
			appProperties,
			new TurnDataParser(new ObjectMapper()),
			new TurnLifecycleValidator(TestTimeZones.ALL)
		);

		assertThatThrownBy(loader::getLoadedTurnData)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Turn data has not been loaded yet");
	}

	@Test
	void shouldLoadSlasAndDeduplicatedEventsAtStartup() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, """
			| Airport | Airport code | Target turn time |
			|---|---|---:|
			| London Gatwick | `LGW` | 40 minutes |
			""");

		Path eventsFile = tempDir.resolve("turn-events.json");
		Files.writeString(eventsFile, """
			[
			  {
			    "eventId": "evt-001",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftArrival",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:02:00"
			  },
			  {
			    "eventId": "evt-002",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftUnloading",
			    "state": "STARTED",
			    "eventDateTime": "2026-08-03T06:03:00"
			  },
			  {
			    "eventId": "evt-003",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftUnloading",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:08:00"
			  },
			  {
			    "eventId": "evt-004",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftCleaning",
			    "state": "STARTED",
			    "eventDateTime": "2026-08-03T06:09:00"
			  },
			  {
			    "eventId": "evt-005",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftCleaning",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:12:00"
			  },
			  {
			    "eventId": "evt-006",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftLoading",
			    "state": "STARTED",
			    "eventDateTime": "2026-08-03T06:13:00"
			  },
			  {
			    "eventId": "evt-007",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftLoading",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:19:00"
			  },
			  {
			    "eventId": "evt-008",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "departurePreparation",
			    "state": "STARTED",
			    "eventDateTime": "2026-08-03T06:20:00"
			  },
			  {
			    "eventId": "evt-009",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "departurePreparation",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:24:00"
			  },
			  {
			    "eventId": "evt-010",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftDeparture",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:26:00"
			  },
			  {
			    "eventId": "evt-010",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftDeparture",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:26:00"
			  }
			]
			""");

		AppProperties appProperties = new AppProperties();
		appProperties.getData().setSlasPath(slasFile.toString());
		appProperties.getData().setEventsPath(eventsFile.toString());
		TurnDataLoader loader = new TurnDataLoader(
			appProperties,
			new TurnDataParser(new ObjectMapper()),
			new TurnLifecycleValidator(TestTimeZones.ALL)
		);

		loader.loadAtStartup();

		assertThat(loader.getLoadedTurnData().airportSlas()).containsKey("LGW");
		assertThat(loader.getLoadedTurnData().events()).hasSize(10);
	}

	@Test
	void shouldFailStartupWhenTurnLifecycleIsIncomplete() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, """
			| Airport | Airport code | Target turn time |
			|---|---|---:|
			| London Gatwick | `LGW` | 40 minutes |
			""");

		Path eventsFile = tempDir.resolve("turn-events.json");
		Files.writeString(eventsFile, """
			[
			  {
			    "eventId": "evt-001",
			    "flightNumber": "EZY8101",
			    "airportCode": "LGW",
			    "eventType": "aircraftArrival",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:02:00"
			  }
			]
			""");

		AppProperties appProperties = new AppProperties();
		appProperties.getData().setSlasPath(slasFile.toString());
		appProperties.getData().setEventsPath(eventsFile.toString());
		TurnDataLoader loader = new TurnDataLoader(
			appProperties,
			new TurnDataParser(new ObjectMapper()),
			new TurnLifecycleValidator(TestTimeZones.ALL)
		);

		assertThatThrownBy(loader::loadAtStartup)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("missing aircraftDeparture COMPLETED");
	}
}
