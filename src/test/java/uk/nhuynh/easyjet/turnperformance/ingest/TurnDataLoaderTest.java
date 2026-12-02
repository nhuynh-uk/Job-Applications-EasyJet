package uk.nhuynh.easyjet.turnperformance.ingest;

import module java.base;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.domain.LoadedTurnData;
import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

class TurnDataLoaderTest {

	@TempDir
	Path tempDir;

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

		TurnDataLoader loader = new TurnDataLoader(
			slasFile,
			eventsFile,
			new TurnDataParser(new ObjectMapper()),
			new TurnLifecycleValidator(TestTimeZones.ALL)
		);

		LoadedTurnData loaded = loader.load();

		assertThat(loaded.airportSlas()).containsKey("LGW");
		assertThat(loaded.events()).hasSize(10);
		assertThat(loaded.rawEventCount()).isEqualTo(loaded.events().size() + loaded.collapsedDuplicateCount());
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

		TurnDataLoader loader = new TurnDataLoader(
			slasFile,
			eventsFile,
			new TurnDataParser(new ObjectMapper()),
			new TurnLifecycleValidator(TestTimeZones.ALL)
		);

		assertThatThrownBy(loader::load)
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("missing aircraftDeparture COMPLETED");
	}
}
