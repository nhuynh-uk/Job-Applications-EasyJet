package uk.nhuynh.easyjet.turnperformance.ingest;

import module java.base;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

@Component
public class TurnDataParser {

	private static final Pattern SLA_ROW_PATTERN =
		Pattern.compile("^\\|\\s*[^|]+\\|\\s*`([A-Z]{3})`\\s*\\|\\s*(\\d+)\\s+minutes\\s*\\|\\s*$");

	private static final Pattern TABLE_DIVIDER_PATTERN = Pattern.compile("^\\|[\\s:|-]+\\|?\\s*$");

	/**
	 * Airport-local date-time (the contract's form) or, when a source supplies one, a
	 * date-time with a UTC offset, which is then authoritative.
	 */
	private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ISO_DATE_TIME;

	private final ObjectMapper objectMapper;

	public TurnDataParser(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public Map<String, AirportSla> parseAirportSlas(Path slasPath) {
		List<String> lines;
		try {
			lines = Files.readAllLines(slasPath, StandardCharsets.UTF_8);
		} catch (IOException exception) {
			throw new IllegalStateException("Failed to read airport SLA file: " + slasPath, exception);
		}

		Map<String, AirportSla> slasByAirport = new LinkedHashMap<>();
		for (String line : lines) {
			Matcher matcher = SLA_ROW_PATTERN.matcher(line);
			if (!matcher.matches()) {
				if (isUnrecognisedTableRow(line)) {
					throw new IllegalStateException(
						"Unrecognised SLA table row (expected '| name | `CODE` | N minutes |'): '" + line.trim()
							+ "' in file: " + slasPath
					);
				}
				continue;
			}
			String airportCode = matcher.group(1);
			int targetTurnMinutes = Integer.parseInt(matcher.group(2));
			if (targetTurnMinutes <= 0) {
				throw new IllegalStateException(
					"SLA target for airport code '" + airportCode + "' must be positive but was "
						+ targetTurnMinutes + " in file: " + slasPath
				);
			}
			AirportSla previous = slasByAirport.putIfAbsent(airportCode, new AirportSla(airportCode, targetTurnMinutes));
			if (previous != null) {
				throw new IllegalStateException(
					"Duplicate SLA row found for airport code '" + airportCode + "' in file: " + slasPath
				);
			}
		}

		if (slasByAirport.isEmpty()) {
			throw new IllegalStateException("No SLA rows were parsed from file: " + slasPath);
		}

		// Keep file order so the SLA endpoint is deterministic.
		return Collections.unmodifiableMap(slasByAirport);
	}

	public List<TurnEvent> parseTurnEvents(Path eventsPath) {
		List<TurnEventJsonRecord> jsonRecords;
		try {
			jsonRecords = objectMapper.readValue(
				Files.readString(eventsPath, StandardCharsets.UTF_8),
				new TypeReference<List<TurnEventJsonRecord>>() {
				}
			);
		} catch (IOException exception) {
			throw new IllegalStateException("Failed to parse turn events file: " + eventsPath, exception);
		}

		if (jsonRecords == null || jsonRecords.isEmpty()) {
			throw new IllegalStateException("No turn events were parsed from file: " + eventsPath);
		}

		List<TurnEvent> parsed = new ArrayList<>(jsonRecords.size());
		for (int index = 0; index < jsonRecords.size(); index++) {
			TurnEventJsonRecord jsonRecord = jsonRecords.get(index);
			String eventId = requireNonBlank(jsonRecord.eventId(), "eventId", index, eventsPath);
			String flightNumber = requireNonBlank(jsonRecord.flightNumber(), "flightNumber", index, eventsPath);
			String airportCode = requireNonBlank(jsonRecord.airportCode(), "airportCode", index, eventsPath);
			String eventType = requireNonBlank(jsonRecord.eventType(), "eventType", index, eventsPath);
			String state = requireNonBlank(jsonRecord.state(), "state", index, eventsPath);
			String eventDateTime = requireNonBlank(jsonRecord.eventDateTime(), "eventDateTime", index, eventsPath);

			try {
				TemporalAccessor timestamp = TIMESTAMP.parseBest(
					eventDateTime, OffsetDateTime::from, LocalDateTime::from);
				LocalDateTime local = timestamp instanceof OffsetDateTime withOffset
					? withOffset.toLocalDateTime()
					: (LocalDateTime) timestamp;
				ZoneOffset offset = timestamp instanceof OffsetDateTime withOffset ? withOffset.getOffset() : null;
				parsed.add(new TurnEvent(
					eventId,
					flightNumber,
					airportCode,
					EventType.valueOf(eventType),
					EventState.valueOf(state),
					local,
					offset
				));
			} catch (RuntimeException exception) {
				throw new IllegalStateException(
					"Failed to parse turn event '" + eventId + "' (row index " + index + ", flightNumber="
						+ flightNumber + ", airportCode=" + airportCode + ") from file: " + eventsPath,
					exception
				);
			}
		}

		return List.copyOf(parsed);
	}

	public List<TurnEvent> deduplicateByEventId(List<TurnEvent> events) {
		Map<String, TurnEvent> deduplicated = new LinkedHashMap<>();
		for (TurnEvent event : events) {
			TurnEvent previous = deduplicated.putIfAbsent(event.eventId(), event);
			if (previous == null || previous.equals(event)) {
				continue;
			}
			throw new IllegalStateException(
				"Conflicting duplicate eventId '" + event.eventId() + "'. Existing="
					+ previous + ", New=" + event
			);
		}
		return List.copyOf(deduplicated.values());
	}

	/** A table row that is neither the header nor the divider, yet did not parse as an SLA row. */
	private boolean isUnrecognisedTableRow(String line) {
		String trimmed = line.trim();
		return trimmed.startsWith("|")
			&& !TABLE_DIVIDER_PATTERN.matcher(trimmed).matches()
			&& !trimmed.toLowerCase(Locale.ROOT).contains("airport code");
	}

	/**
	 * Event IDs that appear more than once, in first-seen order. Used to report
	 * (not hide) repeated records that {@link #deduplicateByEventId} collapses.
	 */
	public List<String> repeatedEventIds(List<TurnEvent> events) {
		Map<String, Integer> occurrences = new LinkedHashMap<>();
		for (TurnEvent event : events) {
			occurrences.merge(event.eventId(), 1, Integer::sum);
		}
		return occurrences.entrySet().stream()
			.filter(entry -> entry.getValue() > 1)
			.map(Map.Entry::getKey)
			.toList();
	}

	private String requireNonBlank(String value, String fieldName, int rowIndex, Path eventsPath) {
		if (value == null || value.isBlank()) {
			throw new IllegalStateException(
				"Invalid turn event at row index " + rowIndex + ": field '" + fieldName
					+ "' is required in file: " + eventsPath
			);
		}
		return value;
	}

	private record TurnEventJsonRecord(
		String eventId,
		String flightNumber,
		String airportCode,
		String eventType,
		String state,
		String eventDateTime
	) {
	}
}
