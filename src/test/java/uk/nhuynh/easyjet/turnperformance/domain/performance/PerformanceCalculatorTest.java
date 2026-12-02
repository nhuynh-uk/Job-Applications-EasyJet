package uk.nhuynh.easyjet.turnperformance.domain.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;
import uk.nhuynh.easyjet.turnperformance.domain.TurnOperation;
import uk.nhuynh.easyjet.turnperformance.ingest.TurnDataParser;
import uk.nhuynh.easyjet.turnperformance.testsupport.TestTimeZones;

class PerformanceCalculatorTest {

	private static final LocalDate AUG_3 = LocalDate.parse("2026-08-03");
	private static final LocalDate AUG_4 = LocalDate.parse("2026-08-04");
	private static final LocalDate AUG_9 = LocalDate.parse("2026-08-09");

	private final PerformanceCalculator calculator = new PerformanceCalculator();

	// ---- single turn ----

	@Test
	void evaluatesTurnTotalOperationDurationsAndSla() {
		Turn turn = new Turn("EZY8101", "LGW", zoned("2026-08-03T06:02:00"), zoned("2026-08-03T06:36:00"), List.of(
			new TurnOperation(EventType.aircraftUnloading, zoned("2026-08-03T06:04:00"), zoned("2026-08-03T06:10:00")),
			new TurnOperation(EventType.aircraftCleaning, zoned("2026-08-03T06:11:00"), zoned("2026-08-03T06:15:30"))));

		TurnResult result = calculator.evaluate(turn, 40);

		assertThat(result.flightNumber()).isEqualTo("EZY8101");
		assertThat(result.arrivalDateTime()).isEqualTo(at("2026-08-03T06:02:00"));
		assertThat(result.departureDateTime()).isEqualTo(at("2026-08-03T06:36:00"));
		assertThat(result.totalTurnMinutes()).isEqualByComparingTo("34.0");
		assertThat(result.slaTargetMinutes()).isEqualTo(40);
		assertThat(result.metSla()).isTrue();
		assertThat(result.operations()).extracting(OperationResult::durationMinutes)
			.usingElementComparator(BigDecimal::compareTo)
			.containsExactly(new BigDecimal("6.0"), new BigDecimal("4.5"));
		assertThat(result.operations()).extracting(OperationResult::eventType)
			.containsExactly(EventType.aircraftUnloading, EventType.aircraftCleaning);
	}

	@Test
	void turnExactlyOnTargetMeetsSla() {
		assertThat(calculator.evaluate(turnOf("LGW", "2026-08-03T06:00:00", 40 * 60), 40).metSla()).isTrue();
	}

	@Test
	void turnOneMinuteOverTargetMissesSla() {
		assertThat(calculator.evaluate(turnOf("LGW", "2026-08-03T06:00:00", 41 * 60), 40).metSla()).isFalse();
	}

	@Test
	void slaComparisonUsesUnroundedDurationNotThePublishedRoundedValue() {
		// 40m01s displays as 40.0 minutes but is over a 40 minute target.
		TurnResult result = calculator.evaluate(turnOf("LGW", "2026-08-03T06:00:00", 40 * 60 + 1), 40);

		assertThat(result.totalTurnMinutes()).isEqualByComparingTo("40.0");
		assertThat(result.metSla()).isFalse();
	}

	@Test
	void turnOneSecondUnderTargetMeetsSla() {
		TurnResult result = calculator.evaluate(turnOf("LGW", "2026-08-03T06:00:00", 40 * 60 - 1), 40);

		assertThat(result.totalTurnMinutes()).isEqualByComparingTo("40.0");
		assertThat(result.metSla()).isTrue();
	}

	@Test
	void roundsDurationsToOneDecimalHalfUp() {
		// 34m03s = 34.05 minutes exactly; HALF_UP gives 34.1 (binary doubles would give 34.0).
		assertThat(calculator.evaluate(turnOf("LGW", "2026-08-03T06:00:00", 34 * 60 + 3), 40).totalTurnMinutes())
			.isEqualTo(new BigDecimal("34.1"));
		// 34m02s = 34.0333... minutes.
		assertThat(calculator.evaluate(turnOf("LGW", "2026-08-03T06:00:00", 34 * 60 + 2), 40).totalTurnMinutes())
			.isEqualTo(new BigDecimal("34.0"));
	}

	// ---- airport aggregation ----

	@Test
	void summarisesAirportCountsAverageAndCompliance() {
		List<Turn> turns = List.of(
			turnOf("LGW", "2026-08-03T06:00:00", 34 * 60),
			turnOf("LGW", "2026-08-03T09:00:00", 40 * 60),
			turnOf("LGW", "2026-08-04T06:00:00", 46 * 60));

		AirportPerformance result = calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9);

		assertThat(result.airportCode()).isEqualTo("LGW");
		assertThat(result.turnCount()).isEqualTo(3);
		assertThat(result.turnsMeetingSla()).isEqualTo(2);
		assertThat(result.turnsMissingSla()).isEqualTo(1);
		assertThat(result.averageTurnMinutes()).isEqualTo(new BigDecimal("40.0"));
		assertThat(result.slaCompliancePercentage()).isEqualTo(new BigDecimal("66.7"));
		assertThat(result.turns()).extracting(TurnResult::metSla).containsExactly(true, true, false);
	}

	@Test
	void averageIsTheMeanOfUnroundedDurationsNotOfRoundedValues() {
		// 34m03s and 34m02s: exact mean 34.0417 -> 34.0. Averaging the already-rounded values
		// (34.1 and 34.0) would give 34.05 -> 34.1, which is wrong.
		List<Turn> turns = List.of(
			turnOf("LGW", "2026-08-03T06:00:00", 34 * 60 + 3),
			turnOf("LGW", "2026-08-03T09:00:00", 34 * 60 + 2));

		assertThat(calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9).averageTurnMinutes())
			.isEqualTo(new BigDecimal("34.0"));
	}

	@Test
	void roundsCompliancePercentageHalfUp() {
		// 1 of 16 = 6.25 -> 6.3 (HALF_EVEN would give 6.2).
		List<Turn> turns = new ArrayList<>();
		turns.add(turnOf("LGW", "2026-08-03T06:00:00", 30 * 60));
		for (int i = 1; i < 16; i++) {
			turns.add(turnOf("LGW", "2026-08-03T06:00:00", 50 * 60));
		}

		assertThat(calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9).slaCompliancePercentage())
			.isEqualTo(new BigDecimal("6.3"));
	}

	@Test
	void allTurnsMeetingSlaGivesOneHundredPercent() {
		List<Turn> turns = List.of(turnOf("LGW", "2026-08-03T06:00:00", 30 * 60));

		AirportPerformance result = calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9);

		assertThat(result.slaCompliancePercentage()).isEqualTo(new BigDecimal("100.0"));
		assertThat(result.turnsMissingSla()).isZero();
	}

	@Test
	void emptyRangeGivesZeroCountsAndEmptyCollections() {
		List<Turn> turns = List.of(turnOf("LGW", "2026-08-03T06:00:00", 30 * 60));

		AirportPerformance result = calculator.calculateAirport("LGW", 40, turns, AUG_4, AUG_9);

		assertThat(result.turnCount()).isZero();
		assertThat(result.turnsMeetingSla()).isZero();
		assertThat(result.turnsMissingSla()).isZero();
		assertThat(result.averageTurnMinutes()).isEqualTo(new BigDecimal("0.0"));
		assertThat(result.slaCompliancePercentage()).isEqualTo(new BigDecimal("0.0"));
		assertThat(result.dailyPerformance()).isEmpty();
		assertThat(result.turns()).isEmpty();
	}

	@Test
	void noTurnsAtAllGivesEmptyResult() {
		AirportPerformance result = calculator.calculateAirport("LGW", 40, List.of(), AUG_3, AUG_9);

		assertThat(result.turnCount()).isZero();
		assertThat(result.dailyPerformance()).isEmpty();
	}

	@Test
	void rangeIsInclusiveOfBothEndDates() {
		List<Turn> turns = List.of(
			turnOf("LGW", "2026-08-02T23:59:00", 30 * 60),
			turnOf("LGW", "2026-08-03T00:00:00", 30 * 60),
			turnOf("LGW", "2026-08-09T23:59:00", 30 * 60),
			turnOf("LGW", "2026-08-10T00:00:00", 30 * 60));

		AirportPerformance result = calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9);

		assertThat(result.turns()).extracting(TurnResult::arrivalDateTime)
			.containsExactly(at("2026-08-03T00:00:00"), at("2026-08-09T23:59:00"));
	}

	@Test
	void singleDayRangeIsAllowed() {
		List<Turn> turns = List.of(turnOf("LGW", "2026-08-03T06:00:00", 30 * 60));

		assertThat(calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_3).turnCount()).isEqualTo(1);
	}

	@Test
	void midnightCrossingTurnBelongsToArrivalDateOnly() {
		List<Turn> turns = List.of(turnOf("LGW", "2026-08-03T23:50:00", 34 * 60));

		AirportPerformance onArrivalDay = calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_3);
		AirportPerformance onDepartureDay = calculator.calculateAirport("LGW", 40, turns, AUG_4, AUG_4);

		assertThat(onArrivalDay.turnCount()).isEqualTo(1);
		assertThat(onArrivalDay.dailyPerformance()).extracting(DailyPerformance::date).containsExactly(AUG_3);
		assertThat(onDepartureDay.turnCount()).isZero();
	}

	@Test
	void ignoresTurnsFromOtherAirports() {
		List<Turn> turns = List.of(
			turnOf("LGW", "2026-08-03T06:00:00", 30 * 60),
			turnOf("MAN", "2026-08-03T06:00:00", 30 * 60));

		assertThat(calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9).turns()).hasSize(1);
	}

	@Test
	void groupsDailyPerformanceByArrivalDateInAscendingOrder() {
		List<Turn> turns = List.of(
			turnOf("LGW", "2026-08-05T06:00:00", 50 * 60),
			turnOf("LGW", "2026-08-03T09:00:00", 40 * 60),
			turnOf("LGW", "2026-08-03T06:00:00", 31 * 60),
			turnOf("LGW", "2026-08-03T12:00:00", 45 * 60));

		List<DailyPerformance> daily = calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9).dailyPerformance();

		assertThat(daily).extracting(DailyPerformance::date)
			.containsExactly(AUG_3, LocalDate.parse("2026-08-05"));
		assertThat(daily.get(0).turnCount()).isEqualTo(3);
		assertThat(daily.get(0).averageTurnMinutes()).isEqualTo(new BigDecimal("38.7"));
		assertThat(daily.get(0).slaCompliancePercentage()).isEqualTo(new BigDecimal("66.7"));
		assertThat(daily.get(1).turnCount()).isEqualTo(1);
		assertThat(daily.get(1).slaCompliancePercentage()).isEqualTo(new BigDecimal("0.0"));
	}

	@Test
	void turnsAreOrderedByArrival() {
		List<Turn> turns = List.of(
			turnOf("LGW", "2026-08-04T06:00:00", 30 * 60),
			turnOf("LGW", "2026-08-03T06:00:00", 30 * 60));

		assertThat(calculator.calculateAirport("LGW", 40, turns, AUG_3, AUG_9).turns())
			.extracting(TurnResult::arrivalDateTime)
			.containsExactly(at("2026-08-03T06:00:00"), at("2026-08-04T06:00:00"));
	}

	@Test
	void rejectsMissingRangeBounds() {
		assertThatThrownBy(() -> calculator.calculateAirport("LGW", 40, List.of(), null, AUG_9))
			.isInstanceOf(InvalidDateRangeException.class).hasMessageContaining("required");
		assertThatThrownBy(() -> calculator.calculatePortfolio(Map.of(), List.of(), AUG_3, null))
			.isInstanceOf(InvalidDateRangeException.class).hasMessageContaining("required");
	}

	@Test
	void rejectsReversedRange() {
		assertThatThrownBy(() -> calculator.calculateAirport("LGW", 40, List.of(), AUG_9, AUG_3))
			.isInstanceOf(InvalidDateRangeException.class)
			.hasMessageContaining("from");
	}

	// ---- portfolio ----

	@Test
	void portfolioSummarisesOnlyAirportsWithTurnsUsingEachAirportsOwnTarget() {
		Map<String, AirportSla> slas = Map.of(
			"LGW", new AirportSla("LGW", 40),
			"LTN", new AirportSla("LTN", 35),
			"MAN", new AirportSla("MAN", 42));
		List<Turn> turns = List.of(
			turnOf("MAN", "2026-08-03T06:00:00", 42 * 60),
			turnOf("LTN", "2026-08-03T06:00:00", 38 * 60));

		List<AirportPerformance> result = calculator.calculatePortfolio(slas, turns, AUG_3, AUG_9);

		assertThat(result).extracting(AirportPerformance::airportCode).containsExactly("LTN", "MAN");
		assertThat(result.get(0).turnsMissingSla()).isEqualTo(1);
		assertThat(result.get(1).turnsMeetingSla()).isEqualTo(1);
	}

	@Test
	void portfolioForRangeWithNoTurnsIsEmpty() {
		Map<String, AirportSla> slas = Map.of("LGW", new AirportSla("LGW", 40));

		assertThat(calculator.calculatePortfolio(
			slas, List.of(turnOf("LGW", "2026-08-03T06:00:00", 30 * 60)), AUG_4, AUG_9)).isEmpty();
	}

	@Test
	void portfolioFailsClearlyForTurnAtAirportWithoutSla() {
		Map<String, AirportSla> slas = Map.of("LGW", new AirportSla("LGW", 40));

		assertThatThrownBy(() -> calculator.calculatePortfolio(
			slas, List.of(turnOf("XXX", "2026-08-03T06:00:00", 30 * 60)), AUG_3, AUG_9))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("XXX");
	}

	@Test
	void suppliedDatasetHasOneHundredTwentyOfOneHundredFortyTurnsMeetingSla() {
		TurnDataParser parser = new TurnDataParser(new ObjectMapper());
		Map<String, AirportSla> slas = parser.parseAirportSlas(Path.of("data/airport-slas.md"));
		List<Turn> turns = new TurnReconstructor(TestTimeZones.ALL).reconstruct(
			parser.deduplicateByEventId(parser.parseTurnEvents(Path.of("data/turn-events.json"))));

		List<AirportPerformance> portfolio = calculator.calculatePortfolio(slas, turns, AUG_3, AUG_9);

		assertThat(portfolio).extracting(AirportPerformance::airportCode)
			.containsExactly("AMS", "BRS", "LGW", "LTN", "MAN");
		assertThat(portfolio.stream().mapToInt(AirportPerformance::turnCount).sum()).isEqualTo(140);
		assertThat(portfolio.stream().mapToInt(AirportPerformance::turnsMeetingSla).sum()).isEqualTo(120);
		assertThat(portfolio).allSatisfy(airport -> {
			assertThat(airport.turnCount()).isEqualTo(28);
			assertThat(airport.dailyPerformance()).hasSize(7);
		});
	}

	// ---- helpers ----

	private static LocalDateTime at(String value) {
		return LocalDateTime.parse(value);
	}

	private static ZonedDateTime zoned(String value) {
		return at(value).atZone(TestTimeZones.LONDON);
	}

	private static Turn turnOf(String airport, String arrival, long totalSeconds) {
		ZonedDateTime arrivalAt = zoned(arrival);
		return new Turn("EZY1", airport, arrivalAt, arrivalAt.plusSeconds(totalSeconds), List.of());
	}
}
