package uk.nhuynh.easyjet.turnperformance.domain.performance;

import module java.base;

import java.math.BigDecimal;
import java.util.List;

/**
 * Performance of one airport over a date range. Averages and percentages are rounded
 * to one decimal place (HALF_UP); an empty range gives zero counts and empty lists.
 *
 * @param dailyPerformance only dates that have turns, ascending
 * @param turns            ordered by arrival time
 */
public record AirportPerformance(
	String airportCode,
	int turnCount,
	BigDecimal averageTurnMinutes,
	int turnsMeetingSla,
	int turnsMissingSla,
	BigDecimal slaCompliancePercentage,
	List<DailyPerformance> dailyPerformance,
	List<TurnResult> turns
) {
}
