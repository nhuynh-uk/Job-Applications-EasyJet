package uk.nhuynh.easyjet.turnperformance.service;

import module java.base;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;
import uk.nhuynh.easyjet.turnperformance.loader.LoadedTurnData;
import uk.nhuynh.easyjet.turnperformance.loader.TurnDataLoader;

/**
 * Application entry point for the API. The source data is static, so turns are
 * reconstructed once when the service is created and every query is an in-memory
 * calculation.
 */
@Service
public class TurnPerformanceService {

	private final Map<String, AirportSla> slas;
	private final List<Turn> turns;
	private final PerformanceCalculator calculator = new PerformanceCalculator();

	public TurnPerformanceService(TurnDataLoader loader) {
		LoadedTurnData data = loader.getLoadedTurnData();
		this.slas = data.airportSlas();
		this.turns = new TurnReconstructor().reconstruct(data.events());
	}

	/** SLA definitions in source-file order. */
	public List<AirportSla> airportSlas() {
		return List.copyOf(slas.values());
	}

	/**
	 * @throws InvalidDateRangeException if {@code from} is after {@code to}
	 */
	public List<AirportPerformance> portfolioPerformance(LocalDate from, LocalDate to) {
		requireValidRange(from, to);
		return calculator.calculatePortfolio(slas, turns, from, to);
	}

	/**
	 * @throws AirportNotFoundException  if the (case-sensitive) code has no SLA
	 * @throws InvalidDateRangeException if {@code from} is after {@code to}
	 */
	public AirportPerformance airportPerformance(String airportCode, LocalDate from, LocalDate to) {
		AirportSla sla = slas.get(airportCode);
		if (sla == null) {
			throw new AirportNotFoundException(airportCode);
		}
		requireValidRange(from, to);
		return calculator.calculateAirport(airportCode, sla.targetTurnMinutes(), turns, from, to);
	}

	private static void requireValidRange(LocalDate from, LocalDate to) {
		if (from.isAfter(to)) {
			throw new InvalidDateRangeException(from, to);
		}
	}
}
