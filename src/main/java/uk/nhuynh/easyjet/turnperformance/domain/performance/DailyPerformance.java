package uk.nhuynh.easyjet.turnperformance.domain.performance;

import module java.base;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Performance of one airport on one local arrival date. */
public record DailyPerformance(
	LocalDate date,
	int turnCount,
	BigDecimal averageTurnMinutes,
	BigDecimal slaCompliancePercentage
) {
}
