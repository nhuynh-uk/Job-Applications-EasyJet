package uk.nhuynh.easyjet.turnperformance.testsupport;

import java.time.ZoneId;
import java.util.Map;

import uk.nhuynh.easyjet.turnperformance.domain.AirportTimeZones;

/** The production airport zones, for tests that build turns directly. */
public final class TestTimeZones {

	public static final ZoneId LONDON = ZoneId.of("Europe/London");
	public static final ZoneId AMSTERDAM = ZoneId.of("Europe/Amsterdam");

	public static final AirportTimeZones ALL = AirportTimeZones.of(Map.of(
		"LGW", LONDON,
		"LTN", LONDON,
		"MAN", LONDON,
		"BRS", LONDON,
		"AMS", AMSTERDAM));

	private TestTimeZones() {
	}
}
