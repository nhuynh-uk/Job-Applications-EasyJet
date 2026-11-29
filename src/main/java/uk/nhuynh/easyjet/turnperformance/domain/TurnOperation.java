package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * One ground operation within a turn, from its STARTED to its COMPLETED event.
 */
public record TurnOperation(
	EventType eventType,
	LocalDateTime startedAt,
	LocalDateTime completedAt
) {

	public Duration duration() {
		return Duration.between(startedAt, completedAt);
	}
}
