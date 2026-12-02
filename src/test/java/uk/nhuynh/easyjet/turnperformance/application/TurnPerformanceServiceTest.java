package uk.nhuynh.easyjet.turnperformance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.EventState;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.LoadedTurnData;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;
import uk.nhuynh.easyjet.turnperformance.domain.performance.AirportPerformance;
import uk.nhuynh.easyjet.turnperformance.domain.performance.InvalidDateRangeException;
import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

/** The airport/date index must return exactly what a full scan would. */
class TurnPerformanceServiceTest {

	private static final LocalDate AUG_3 = LocalDate.parse("2026-08-03");
	private static final LocalDate AUG_4 = LocalDate.parse("2026-08-04");
	private static final LocalDate AUG_5 = LocalDate.parse("2026-08-05");

	private int sequence;
	private final TurnPerformanceService service = service(7);

	private TurnPerformanceService service(int maxRangeDays) {
		Map<String, AirportSla> slas = new LinkedHashMap<>();
		slas.put("LGW", new AirportSla("LGW", 40));
		slas.put("MAN", new AirportSla("MAN", 42));
		slas.put("AMS", new AirportSla("AMS", 45));
		List<TurnEvent> events = new ArrayList<>();
		events.addAll(turn("EZY1", "LGW", "2026-08-03T06:00:00"));
		events.addAll(turn("EZY1", "LGW", "2026-08-04T06:00:00"));
		events.addAll(turn("EZY1", "LGW", "2026-08-05T06:00:00"));
		events.addAll(turn("EZY2", "MAN", "2026-08-04T23:50:00"));
		return new TurnPerformanceService(new LoadedTurnData(slas, events, events.size()), TestTimeZones.ALL, maxRangeDays);
	}

	@Test
	void airportRangeIncludesBothEndsAndNothingOutside() {
		assertThat(service.airportPerformance("LGW", AUG_4, AUG_4).turnCount()).isEqualTo(1);
		assertThat(service.airportPerformance("LGW", AUG_3, AUG_5).turnCount()).isEqualTo(3);
		assertThat(service.airportPerformance("LGW", AUG_5, LocalDate.parse("2026-08-09")).turnCount()).isEqualTo(1);
	}

	@Test
	void anAirportWithAnSlaButNoTurnsIsEmptyNotMissing() {
		AirportPerformance ams = service.airportPerformance("AMS", AUG_3, AUG_5);

		assertThat(ams.turnCount()).isZero();
		assertThat(ams.turns()).isEmpty();
	}

	@Test
	void portfolioListsOnlyAirportsWithTurnsInRange() {
		assertThat(service.portfolioPerformance(AUG_3, AUG_3)).extracting(AirportPerformance::airportCode)
			.containsExactly("LGW");
		assertThat(service.portfolioPerformance(AUG_3, AUG_5)).extracting(AirportPerformance::airportCode)
			.containsExactly("LGW", "MAN");
		assertThat(service.portfolioPerformance(LocalDate.parse("2026-09-01"), LocalDate.parse("2026-09-02")))
			.isEmpty();
	}

	@Test
	void lateEveningTurnIsIndexedOnItsArrivalDate() {
		assertThat(service.airportPerformance("MAN", AUG_4, AUG_4).turnCount()).isEqualTo(1);
		assertThat(service.airportPerformance("MAN", AUG_5, AUG_5).turnCount()).isZero();
	}

	@Test
	void reportsHowManyTurnsAreHeld() {
		assertThat(service.turnCount()).isEqualTo(4);
	}

	@Test
	void unknownAirportAndBadRangesAreRejected() {
		assertThatThrownBy(() -> service.airportPerformance("XXX", AUG_3, AUG_5))
			.isInstanceOf(AirportNotFoundException.class);
		assertThatThrownBy(() -> service.airportPerformance("LGW", AUG_5, AUG_3))
			.isInstanceOf(InvalidDateRangeException.class);
		assertThatThrownBy(() -> service.portfolioPerformance(AUG_3, LocalDate.parse("2026-08-10")))
			.isInstanceOf(InvalidDateRangeException.class)
			.hasMessage("The date range must not exceed 7 days");
		assertThat(service.portfolioPerformance(AUG_3, LocalDate.parse("2026-08-09"))).isNotEmpty();
	}

	private List<TurnEvent> turn(String flight, String airport, String arrival) {
		LocalDateTime t = LocalDateTime.parse(arrival);
		EventType[] types = {EventType.aircraftArrival, EventType.aircraftUnloading, EventType.aircraftUnloading,
			EventType.aircraftCleaning, EventType.aircraftCleaning, EventType.aircraftLoading, EventType.aircraftLoading,
			EventType.departurePreparation, EventType.departurePreparation, EventType.aircraftDeparture};
		EventState[] states = {EventState.COMPLETED, EventState.STARTED, EventState.COMPLETED, EventState.STARTED,
			EventState.COMPLETED, EventState.STARTED, EventState.COMPLETED, EventState.STARTED, EventState.COMPLETED,
			EventState.COMPLETED};
		List<TurnEvent> events = new ArrayList<>();
		for (int i = 0; i < types.length; i++) {
			events.add(new TurnEvent("e" + (++sequence), flight, airport, types[i], states[i], t.plusMinutes(i * 3L)));
		}
		return events;
	}
}
