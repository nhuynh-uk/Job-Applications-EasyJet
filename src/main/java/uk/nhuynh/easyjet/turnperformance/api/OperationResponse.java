package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.performance.OperationResult;

public record OperationResponse(
	EventType eventType,
	LocalDateTime startedAt,
	LocalDateTime completedAt,
	BigDecimal durationMinutes
) {

	static OperationResponse from(OperationResult operation) {
		return new OperationResponse(
			operation.eventType(), operation.startedAt(), operation.completedAt(), operation.durationMinutes());
	}
}
