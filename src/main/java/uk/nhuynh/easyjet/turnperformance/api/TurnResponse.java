package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import uk.nhuynh.easyjet.turnperformance.domain.performance.TurnResult;

public record TurnResponse(
	String flightNumber,
	LocalDateTime arrivalDateTime,
	LocalDateTime departureDateTime,
	BigDecimal totalTurnMinutes,
	int slaTargetMinutes,
	boolean metSla,
	List<OperationResponse> operations
) {

	static TurnResponse from(TurnResult turn) {
		return new TurnResponse(
			turn.flightNumber(),
			turn.arrivalDateTime(),
			turn.departureDateTime(),
			turn.totalTurnMinutes(),
			turn.slaTargetMinutes(),
			turn.metSla(),
			turn.operations().stream().map(OperationResponse::from).toList()
		);
	}
}
