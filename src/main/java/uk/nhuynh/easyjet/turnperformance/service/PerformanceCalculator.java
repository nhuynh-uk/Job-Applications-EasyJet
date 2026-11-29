package uk.nhuynh.easyjet.turnperformance.service;

import module java.base;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;

/**
 * Pure performance calculations over reconstructed turns, shared by every endpoint.
 *
 * <p>Policy (ADR-001): SLA comparison and averages use exact durations in seconds;
 * only published values are rounded, to one decimal place with {@code HALF_UP}.
 * A turn is attributed to the local date of its arrival, and ranges are inclusive.
 */
public class PerformanceCalculator {

	private static final BigDecimal SECONDS_PER_MINUTE = BigDecimal.valueOf(60);
	private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
	private static final int SCALE = 1;
	private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE);

	public TurnResult evaluate(Turn turn, int slaTargetMinutes) {
		boolean metSla = turn.totalDuration().compareTo(Duration.ofMinutes(slaTargetMinutes)) <= 0;
		List<OperationResult> operations = turn.operations().stream()
			.map(op -> new OperationResult(
				op.eventType(), op.startedAt().toLocalDateTime(), op.completedAt().toLocalDateTime(),
				minutes(op.duration())))
			.toList();
		return new TurnResult(
			turn.flightNumber(),
			turn.arrivalDateTime().toLocalDateTime(),
			turn.departureDateTime().toLocalDateTime(),
			minutes(turn.totalDuration()),
			slaTargetMinutes,
			metSla,
			operations
		);
	}

	/**
	 * @param turns turns of any airport and date; those not at {@code airportCode} or outside
	 *              the inclusive range are ignored
	 * @throws IllegalArgumentException if {@code from} is after {@code to}
	 */
	public AirportPerformance calculateAirport(
		String airportCode,
		int slaTargetMinutes,
		List<Turn> turns,
		LocalDate from,
		LocalDate to
	) {
		requireValidRange(from, to);
		List<Turn> inScope = turns.stream()
			.filter(turn -> turn.airportCode().equals(airportCode))
			.filter(turn -> !turn.arrivalDate().isBefore(from) && !turn.arrivalDate().isAfter(to))
			.sorted(Comparator.comparing((Turn turn) -> turn.arrivalDateTime().toInstant()))
			.toList();

		List<TurnResult> results = inScope.stream().map(turn -> evaluate(turn, slaTargetMinutes)).toList();
		Aggregate overall = aggregate(inScope, results);

		Map<LocalDate, List<Integer>> indexesByDate = new TreeMap<>();
		for (int i = 0; i < inScope.size(); i++) {
			indexesByDate.computeIfAbsent(inScope.get(i).arrivalDate(), unused -> new ArrayList<>()).add(i);
		}
		List<DailyPerformance> daily = new ArrayList<>();
		indexesByDate.forEach((date, indexes) -> {
			Aggregate day = aggregate(
				indexes.stream().map(inScope::get).toList(),
				indexes.stream().map(results::get).toList()
			);
			daily.add(new DailyPerformance(date, day.count(), day.averageMinutes(), day.compliancePercentage()));
		});

		return new AirportPerformance(
			airportCode,
			overall.count(),
			overall.averageMinutes(),
			overall.met(),
			overall.count() - overall.met(),
			overall.compliancePercentage(),
			List.copyOf(daily),
			results
		);
	}

	/**
	 * One result per airport that has turns in the range, ordered by airport code.
	 *
	 * @throws IllegalStateException if a turn is at an airport with no SLA
	 */
	public List<AirportPerformance> calculatePortfolio(
		Map<String, AirportSla> slas,
		List<Turn> turns,
		LocalDate from,
		LocalDate to
	) {
		requireValidRange(from, to);
		List<AirportPerformance> results = new ArrayList<>();
		turns.stream()
			.map(Turn::airportCode)
			.distinct()
			.sorted()
			.forEach(airportCode -> {
				AirportSla sla = slas.get(airportCode);
				if (sla == null) {
					throw new IllegalStateException("No SLA defined for airport code '" + airportCode + "'");
				}
				AirportPerformance performance = calculateAirport(airportCode, sla.targetTurnMinutes(), turns, from, to);
				if (performance.turnCount() > 0) {
					results.add(performance);
				}
			});
		return List.copyOf(results);
	}

	private Aggregate aggregate(List<Turn> turns, List<TurnResult> results) {
		int count = turns.size();
		if (count == 0) {
			return new Aggregate(0, 0, ZERO, ZERO);
		}
		long totalSeconds = turns.stream().mapToLong(turn -> turn.totalDuration().toSeconds()).sum();
		int met = (int) results.stream().filter(TurnResult::metSla).count();
		BigDecimal average = BigDecimal.valueOf(totalSeconds)
			.divide(SECONDS_PER_MINUTE.multiply(BigDecimal.valueOf(count)), SCALE, RoundingMode.HALF_UP);
		BigDecimal compliance = BigDecimal.valueOf(met).multiply(ONE_HUNDRED)
			.divide(BigDecimal.valueOf(count), SCALE, RoundingMode.HALF_UP);
		return new Aggregate(count, met, average, compliance);
	}

	private static BigDecimal minutes(Duration duration) {
		return BigDecimal.valueOf(duration.toSeconds()).divide(SECONDS_PER_MINUTE, SCALE, RoundingMode.HALF_UP);
	}

	private static void requireValidRange(LocalDate from, LocalDate to) {
		if (from == null || to == null) {
			throw new IllegalArgumentException("from and to are required");
		}
		if (from.isAfter(to)) {
			throw new IllegalArgumentException("from (" + from + ") must not be after to (" + to + ")");
		}
	}

	private record Aggregate(int count, int met, BigDecimal averageMinutes, BigDecimal compliancePercentage) {
	}
}
