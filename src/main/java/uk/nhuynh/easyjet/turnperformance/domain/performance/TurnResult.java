package uk.nhuynh.easyjet.turnperformance.domain.performance;

import module java.base;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A turn evaluated against its airport SLA. {@code totalTurnMinutes} is rounded for
 * display; {@code metSla} is decided on the unrounded duration.
 */
public record TurnResult(
	String flightNumber,
	LocalDateTime arrivalDateTime,
	LocalDateTime departureDateTime,
	BigDecimal totalTurnMinutes,
	int slaTargetMinutes,
	boolean metSla,
	List<OperationResult> operations
) {
}
