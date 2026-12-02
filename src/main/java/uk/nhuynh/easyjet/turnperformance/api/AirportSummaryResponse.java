package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.math.BigDecimal;
import java.util.List;

import uk.nhuynh.easyjet.turnperformance.domain.performance.AirportPerformance;

public record AirportSummaryResponse(
	String airportCode,
	int turnCount,
	BigDecimal averageTurnMinutes,
	int turnsMeetingSla,
	int turnsMissingSla,
	BigDecimal slaCompliancePercentage,
	List<DailyPerformanceResponse> dailyPerformance
) {

	static AirportSummaryResponse from(AirportPerformance performance) {
		return new AirportSummaryResponse(
			performance.airportCode(),
			performance.turnCount(),
			performance.averageTurnMinutes(),
			performance.turnsMeetingSla(),
			performance.turnsMissingSla(),
			performance.slaCompliancePercentage(),
			performance.dailyPerformance().stream().map(DailyPerformanceResponse::from).toList()
		);
	}
}
