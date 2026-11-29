package uk.nhuynh.easyjet.turnperformance.domain;

import module java.base;

import java.time.Duration;
import java.time.ZonedDateTime;

/**
 * One ground operation within a turn, from its STARTED to its COMPLETED event. Times are
 * zoned, so {@link #duration()} is real elapsed time even across a clock change.
 */
public record TurnOperation(
	EventType eventType,
	ZonedDateTime startedAt,
	ZonedDateTime completedAt
) {

	public Duration duration() {
		return Duration.between(startedAt, completedAt);
	}
}
