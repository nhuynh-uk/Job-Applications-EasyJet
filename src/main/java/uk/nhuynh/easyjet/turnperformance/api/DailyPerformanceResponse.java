package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.math.BigDecimal;
import java.time.LocalDate;

import uk.nhuynh.easyjet.turnperformance.domain.performance.DailyPerformance;

public record DailyPerformanceResponse(
	LocalDate date,
	int turnCount,
	BigDecimal averageTurnMinutes,
	BigDecimal slaCompliancePercentage
) {

	static DailyPerformanceResponse from(DailyPerformance day) {
		return new DailyPerformanceResponse(
			day.date(), day.turnCount(), day.averageTurnMinutes(), day.slaCompliancePercentage());
	}
}
