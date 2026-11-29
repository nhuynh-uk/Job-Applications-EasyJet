package uk.nhuynh.easyjet.turnperformance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.Test;

import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

class AirportTimeZonesTest {

	private final AirportTimeZones zones = TestTimeZones.ALL;

	@Test
	void summerLocalTimeGetsBritishSummerTimeOffset() {
		ZonedDateTime at = zones.toZoned(event("LGW", "2026-08-03T06:02:00", null));

		assertThat(at.getOffset()).isEqualTo(ZoneOffset.ofHours(1));
		assertThat(at.toLocalDateTime()).isEqualTo(LocalDateTime.parse("2026-08-03T06:02:00"));
	}

	@Test
	void winterLocalTimeGetsGmt() {
		assertThat(zones.toZoned(event("LGW", "2026-01-15T06:02:00", null)).getOffset()).isEqualTo(ZoneOffset.UTC);
	}

	@Test
	void eachAirportUsesItsOwnZone() {
		ZonedDateTime london = zones.toZoned(event("LGW", "2026-08-03T06:00:00", null));
		ZonedDateTime amsterdam = zones.toZoned(event("AMS", "2026-08-03T06:00:00", null));

		assertThat(Duration.between(amsterdam, london)).isEqualTo(Duration.ofHours(1));
	}

	@Test
	void amsterdamWinterIsOneHourAheadOfUtc() {
		assertThat(zones.toZoned(event("AMS", "2026-01-15T06:00:00", null)).getOffset())
			.isEqualTo(ZoneOffset.ofHours(1));
	}

	@Test
	void rejectsALocalTimeThatNeverHappened() {
		// 01:30 on 2026-03-29 does not exist in London: clocks jump from 01:00 to 02:00.
		assertThatThrownBy(() -> zones.toZoned(event("LGW", "2026-03-29T01:30:00", null)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("eventId 'evt-1'")
			.hasMessageContaining("flight EZY1 at LGW")
			.hasMessageContaining("does not exist");
	}

	@Test
	void rejectsALocalTimeThatHappenedTwiceNamingBothOffsets() {
		// 01:30 on 2026-10-25 happens at +01:00 and again at +00:00 in London.
		assertThatThrownBy(() -> zones.toZoned(event("LGW", "2026-10-25T01:30:00", null)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Ambiguous timestamp")
			.hasMessageContaining("+01:00")
			.hasMessageContaining("Z")
			.hasMessageContaining("must include an offset");
	}

	@Test
	void anExplicitOffsetResolvesTheAmbiguityAndIsAuthoritative() {
		ZonedDateTime first = zones.toZoned(event("LGW", "2026-10-25T01:30:00", ZoneOffset.ofHours(1)));
		ZonedDateTime second = zones.toZoned(event("LGW", "2026-10-25T01:30:00", ZoneOffset.UTC));

		assertThat(Duration.between(first, second)).isEqualTo(Duration.ofHours(1));
		assertThat(first.toLocalDateTime()).isEqualTo(second.toLocalDateTime());
	}

	@Test
	void anExplicitOffsetIsConvertedToTheAirportsLocalTime() {
		// 06:00 UTC in August is 07:00 in London.
		ZonedDateTime at = zones.toZoned(event("LGW", "2026-08-03T06:00:00", ZoneOffset.UTC));

		assertThat(at.toLocalDateTime()).isEqualTo(LocalDateTime.parse("2026-08-03T07:00:00"));
		assertThat(at.toLocalDate()).isEqualTo(LocalDate.parse("2026-08-03"));
	}

	@Test
	void anExplicitOffsetAcrossMidnightMovesTheReportingDateToTheAirportsLocalDate() {
		// 23:30 UTC on 3 Aug is 00:30 on 4 Aug in London.
		assertThat(zones.toZoned(event("LGW", "2026-08-03T23:30:00", ZoneOffset.UTC)).toLocalDate())
			.isEqualTo(LocalDate.parse("2026-08-04"));
	}

	@Test
	void unknownAirportNamesTheSettingToAdd() {
		assertThatThrownBy(() -> zones.zoneFor("XXX"))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("No time zone configured for airport 'XXX'")
			.hasMessageContaining("app.airports.time-zones[XXX]");
	}

	private static TurnEvent event(String airport, String local, ZoneOffset offset) {
		return new TurnEvent(
			"evt-1", "EZY1", airport, EventType.aircraftArrival, EventState.COMPLETED,
			LocalDateTime.parse(local), offset);
	}
}
