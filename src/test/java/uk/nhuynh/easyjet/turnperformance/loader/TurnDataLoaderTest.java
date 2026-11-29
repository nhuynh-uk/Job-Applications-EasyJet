package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.config.AppProperties;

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
		TurnDataLoader loader = new TurnDataLoader(appProperties, new TurnDataParser(new ObjectMapper()));

		loader.loadAtStartup();

		assertThat(loader.getLoadedTurnData().airportSlas()).containsKey("LGW");
		assertThat(loader.getLoadedTurnData().events()).hasSize(1);
	}
}
