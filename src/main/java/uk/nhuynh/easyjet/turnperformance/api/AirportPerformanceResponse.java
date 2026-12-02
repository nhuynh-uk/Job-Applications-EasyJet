package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import uk.nhuynh.easyjet.turnperformance.domain.performance.AirportPerformance;

public record AirportPerformanceResponse(
	String airportCode,
	LocalDate from,
	LocalDate to,
	int turnCount,
	BigDecimal averageTurnMinutes,
	int turnsMeetingSla,
	int turnsMissingSla,
	BigDecimal slaCompliancePercentage,
	List<DailyPerformanceResponse> dailyPerformance,
	List<TurnResponse> turns
) {

	static AirportPerformanceResponse from(LocalDate from, LocalDate to, AirportPerformance performance) {
		return new AirportPerformanceResponse(
			performance.airportCode(),
			from,
			to,
			performance.turnCount(),
			performance.averageTurnMinutes(),
			performance.turnsMeetingSla(),
			performance.turnsMissingSla(),
			performance.slaCompliancePercentage(),
			performance.dailyPerformance().stream().map(DailyPerformanceResponse::from).toList(),
			performance.turns().stream().map(TurnResponse::from).toList()
		);
	}
}
