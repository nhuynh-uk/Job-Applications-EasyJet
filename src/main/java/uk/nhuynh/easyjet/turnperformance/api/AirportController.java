package uk.nhuynh.easyjet.turnperformance.api;

import module java.base;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import uk.nhuynh.easyjet.turnperformance.application.TurnPerformanceService;

/**
 * Airport endpoints matching {@code docs/reference/contracts/api-contract.md}.
 * {@code from}/{@code to} are required, inclusive ISO dates. Airport codes are
 * case-sensitive ({@code LGW}, not {@code lgw}), like every other contract value.
 */
@RestController
@RequestMapping("/api/airports")
public class AirportController {

	private final TurnPerformanceService service;

	public AirportController(TurnPerformanceService service) {
		this.service = service;
	}

	@GetMapping("/slas")
	public List<AirportSlaResponse> airportSlas() {
		return service.airportSlas().stream().map(AirportSlaResponse::from).toList();
	}

	@GetMapping("/performance")
	public PortfolioPerformanceResponse portfolioPerformance(
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
	) {
		return PortfolioPerformanceResponse.from(from, to, service.portfolioPerformance(from, to));
	}

	@GetMapping("/{airportCode}/performance")
	public AirportPerformanceResponse airportPerformance(
		@PathVariable String airportCode,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
	) {
		return AirportPerformanceResponse.from(from, to, service.airportPerformance(airportCode, from, to));
	}
}
