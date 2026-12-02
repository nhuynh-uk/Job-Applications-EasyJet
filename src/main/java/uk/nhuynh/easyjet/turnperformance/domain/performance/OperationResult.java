package uk.nhuynh.easyjet.turnperformance.domain.performance;

import module java.base;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import uk.nhuynh.easyjet.turnperformance.domain.EventType;

/** An operation with its duration in minutes rounded to one decimal place. */
public record OperationResult(
	EventType eventType,
	LocalDateTime startedAt,
	LocalDateTime completedAt,
	BigDecimal durationMinutes
) {
}
