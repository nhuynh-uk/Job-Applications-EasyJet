package uk.nhuynh.easyjet.turnperformance.ingest;

import module java.base;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

class TurnDataParserTest {

	private final TurnDataParser parser = new TurnDataParser(new ObjectMapper());

	@TempDir
	Path tempDir;

	@Test
	void shouldParseSlaMarkdownTable() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, """
			| Airport | Airport code | Target turn time |
			|---|---|---:|
			| London Gatwick | `LGW` | 40 minutes |
			| London Luton | `LTN` | 35 minutes |
			""");

		Map<String, AirportSla> slas = parser.parseAirportSlas(slasFile);

		assertThat(slas)
			.containsEntry("LGW", new AirportSla("LGW", 40))
			.containsEntry("LTN", new AirportSla("LTN", 35));
	}

	@Test
	void shouldParseTurnEventsJsonKeepingLocalDateTimes() throws IOException {
		Path eventsFile = tempDir.resolve("turn-events.json");
		Files.writeString(eventsFile, """
			[
			  {
			    "eventId": "evt-0002",
			    "flightNumber": "EZY200",
			    "airportCode": "LTN",
			    "eventType": "aircraftDeparture",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:36:00"
			  },
			  {
			    "eventId": "evt-0001",
			    "flightNumber": "EZY200",
			    "airportCode": "LTN",
			    "eventType": "aircraftArrival",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:02:00"
			  }
			]
			""");

		List<TurnEvent> events = parser.parseTurnEvents(eventsFile);

		assertThat(events).hasSize(2);
		assertThat(events.get(0))
			.extracting(TurnEvent::eventDateTime, TurnEvent::eventType, TurnEvent::state)
			.containsExactly(LocalDateTime.of(2026, 8, 3, 6, 36), EventType.aircraftDeparture, EventState.COMPLETED);
	}

	@Test
	void shouldDeduplicateIdenticalEventsByEventId() {
		TurnEvent event = new TurnEvent(
			"evt-001",
			"EZY8101",
			"LGW",
			EventType.aircraftArrival,
			EventState.COMPLETED,
			LocalDateTime.of(2026, 8, 3, 6, 2)
		);

		List<TurnEvent> deduplicated = parser.deduplicateByEventId(List.of(event, event));

		assertThat(deduplicated).containsExactly(event);
	}

	@Test
	void shouldReportRepeatedEventIdsWithoutAlteringInput() {
		TurnEvent first = new TurnEvent(
			"evt-001", "EZY8101", "LGW", EventType.aircraftArrival, EventState.COMPLETED,
			LocalDateTime.of(2026, 8, 3, 6, 2));
		TurnEvent second = new TurnEvent(
			"evt-002", "EZY8101", "LGW", EventType.aircraftUnloading, EventState.STARTED,
			LocalDateTime.of(2026, 8, 3, 6, 4));
		List<TurnEvent> raw = List.of(second, first, second, first, second);

		assertThat(parser.repeatedEventIds(raw)).containsExactly("evt-002", "evt-001");
		assertThat(parser.repeatedEventIds(List.of(first, second))).isEmpty();
		assertThat(raw).hasSize(5);
	}

	@Test
	void shouldFailWhenDuplicateEventIdHasConflictingValues() {
		TurnEvent original = new TurnEvent(
			"evt-001",
			"EZY8101",
			"LGW",
			EventType.aircraftArrival,
			EventState.COMPLETED,
			LocalDateTime.of(2026, 8, 3, 6, 2)
		);
		TurnEvent conflicting = new TurnEvent(
			"evt-001",
			"EZY8101",
			"LGW",
			EventType.aircraftArrival,
			EventState.COMPLETED,
			LocalDateTime.of(2026, 8, 3, 6, 3)
		);

		assertThatThrownBy(() -> parser.deduplicateByEventId(List.of(original, conflicting)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Conflicting duplicate eventId 'evt-001'");
	}

	@Test
	void shouldFailClearlyWhenFilesAreMissing() {
		Path missingFile = tempDir.resolve("missing.json");

		assertThatThrownBy(() -> parser.parseTurnEvents(missingFile))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Failed to parse turn events file");
	}

	@Test
	void shouldFailWhenTheEventsFileHoldsNoEvents() throws IOException {
		Path emptyList = tempDir.resolve("empty.json");
		Files.writeString(emptyList, "[]");
		Path jsonNull = tempDir.resolve("null.json");
		Files.writeString(jsonNull, "null");

		assertThatThrownBy(() -> parser.parseTurnEvents(emptyList))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("No turn events were parsed from file")
			.hasMessageContaining("empty.json");
		assertThatThrownBy(() -> parser.parseTurnEvents(jsonNull))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("No turn events were parsed from file");
	}

	@Test
	void shouldFailClearlyWhenSlaFileIsMissing() {
		Path missingSlaFile = tempDir.resolve("missing-slas.md");

		assertThatThrownBy(() -> parser.parseAirportSlas(missingSlaFile))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Failed to read airport SLA file");
	}

	@Test
	void shouldFailWhenDuplicateSlaRowsExist() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, """
			| Airport | Airport code | Target turn time |
			|---|---|---:|
			| London Gatwick | `LGW` | 40 minutes |
			| London Gatwick Duplicate | `LGW` | 41 minutes |
			""");

		assertThatThrownBy(() -> parser.parseAirportSlas(slasFile))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Duplicate SLA row found for airport code 'LGW'");
	}

	@Test
	void shouldFailRatherThanSkipMalformedSlaRow() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, """
			| Airport | Airport code | Target turn time |
			|---|---|---:|
			| London Gatwick | `LGW` | 40 minutes |
			| London Luton | `LTN` | thirty-five minutes |
			""");

		assertThatThrownBy(() -> parser.parseAirportSlas(slasFile))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Unrecognised SLA table row")
			.hasMessageContaining("thirty-five minutes");
	}

	@Test
	void shouldFailWhenNoSlaRowsExist() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, "# Airport turn SLAs\n\nNo table here.\n");

		assertThatThrownBy(() -> parser.parseAirportSlas(slasFile))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("No SLA rows were parsed");
	}

	@Test
	void shouldFailWhenRequiredEventFieldIsAbsent() throws IOException {
		Path invalid = tempDir.resolve("missing-field.json");
		Files.writeString(invalid, """
			[
			  {
			    "eventId": "evt-1",
			    "airportCode": "LGW",
			    "eventType": "aircraftArrival",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:02:00"
			  }
			]
			""");

		assertThatThrownBy(() -> parser.parseTurnEvents(invalid))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("field 'flightNumber' is required");
	}

	@Test
	void shouldFailWhenSlaTargetIsNotPositive() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, """
			| Airport | Airport code | Target turn time |
			|---|---|---:|
			| London Gatwick | `LGW` | 0 minutes |
			""");

		assertThatThrownBy(() -> parser.parseAirportSlas(slasFile))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("must be positive");
	}

	@Test
	void shouldIgnoreProseAndDividerLinesAroundTheSlaTable() throws IOException {
		Path slasFile = tempDir.resolve("airport-slas.md");
		Files.writeString(slasFile, """
			# Airport turn SLAs

			The target is the maximum total turn time.

			| Airport | Airport code | Target turn time |
			|:---|---|---:|
			| London Gatwick | `LGW` | 40 minutes |
			""");

		assertThat(parser.parseAirportSlas(slasFile)).containsOnlyKeys("LGW");
	}

	@Test
	void shouldKeepAnExplicitOffsetWhenTheSourceSuppliesOne() throws IOException {
		Path file = tempDir.resolve("offset.json");
		Files.writeString(file, """
			[
			  {"eventId": "evt-1", "flightNumber": "EZY1", "airportCode": "LGW",
			   "eventType": "aircraftArrival", "state": "COMPLETED", "eventDateTime": "2026-10-25T01:30:00+01:00"},
			  {"eventId": "evt-2", "flightNumber": "EZY1", "airportCode": "LGW",
			   "eventType": "aircraftArrival", "state": "COMPLETED", "eventDateTime": "2026-10-25T01:30:00Z"},
			  {"eventId": "evt-3", "flightNumber": "EZY1", "airportCode": "LGW",
			   "eventType": "aircraftArrival", "state": "COMPLETED", "eventDateTime": "2026-10-25T01:30:00"}
			]
			""");

		List<TurnEvent> events = parser.parseTurnEvents(file);

		assertThat(events).extracting(TurnEvent::offset)
			.containsExactly(java.time.ZoneOffset.ofHours(1), java.time.ZoneOffset.UTC, null);
		assertThat(events).extracting(TurnEvent::eventDateTime)
			.containsOnly(LocalDateTime.of(2026, 10, 25, 1, 30));
	}

	@Test
	void shouldStillRejectMalformedTimestamps() throws IOException {
		Path invalid = tempDir.resolve("bad-time.json");
		Files.writeString(invalid, """
			[
			  {"eventId": "evt-1", "flightNumber": "EZY1", "airportCode": "LGW",
			   "eventType": "aircraftArrival", "state": "COMPLETED", "eventDateTime": "03/08/2026 06:02"}
			]
			""");

		assertThatThrownBy(() -> parser.parseTurnEvents(invalid))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Failed to parse turn event 'evt-1'");
	}

	@Test
	void shouldFailWhenRequiredEventFieldIsBlank() throws IOException {
		Path invalid = tempDir.resolve("invalid-blank-field.json");
		Files.writeString(invalid, """
			[
			  {
			    "eventId": "",
			    "flightNumber": "EZY1234",
			    "airportCode": "LGW",
			    "eventType": "aircraftArrival",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:02:00"
			  }
			]
			""");

		assertThatThrownBy(() -> parser.parseTurnEvents(invalid))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("field 'eventId' is required");
	}

	@Test
	void shouldFailClearlyWhenEventRecordIsInvalid() throws IOException {
		Path invalid = tempDir.resolve("invalid.json");
		Files.writeString(invalid, """
			[
			  {
			    "eventId": "evt-1",
			    "flightNumber": "EZY1234",
			    "airportCode": "LGW",
			    "eventType": "invalidType",
			    "state": "COMPLETED",
			    "eventDateTime": "2026-08-03T06:02:00"
			  }
			]
			""");

		assertThatThrownBy(() -> parser.parseTurnEvents(invalid))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Failed to parse turn event 'evt-1'");
	}
}
