package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.time.LocalDate;
import java.util.List;

import uk.nhuynh.easyjet.turnperformance.domain.performance.AirportPerformance;

public record PortfolioPerformanceResponse(
	LocalDate from,
	LocalDate to,
	List<AirportSummaryResponse> airports
) {

	static PortfolioPerformanceResponse from(LocalDate from, LocalDate to, List<AirportPerformance> airports) {
		return new PortfolioPerformanceResponse(
			from, to, airports.stream().map(AirportSummaryResponse::from).toList());
	}
}
