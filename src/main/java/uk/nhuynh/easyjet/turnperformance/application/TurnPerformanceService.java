package uk.nhuynh.easyjet.turnperformance.application;

import module java.base;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.AirportTimeZones;
import uk.nhuynh.easyjet.turnperformance.domain.LoadedTurnData;
import uk.nhuynh.easyjet.turnperformance.domain.Turn;
import uk.nhuynh.easyjet.turnperformance.domain.performance.AirportPerformance;
import uk.nhuynh.easyjet.turnperformance.domain.performance.InvalidDateRangeException;
import uk.nhuynh.easyjet.turnperformance.domain.performance.PerformanceCalculator;
import uk.nhuynh.easyjet.turnperformance.domain.performance.TurnReconstructor;

/**
 * Application entry point for the API. The source data is static, so turns are
 * reconstructed once and indexed by airport and arrival date; each query then reads only
 * the turns in its range instead of scanning the whole history. Created as a bean in
 * {@code TurnDataConfig}.
 */
public class TurnPerformanceService {

	private final Map<String, AirportSla> slas;
	private final Map<String, NavigableMap<LocalDate, List<Turn>>> turnsByAirportAndDate = new TreeMap<>();
	private final int turnCount;
	private final PerformanceCalculator calculator = new PerformanceCalculator();
	private final int maxRangeDays;

	public TurnPerformanceService(LoadedTurnData data, AirportTimeZones zones, int maxRangeDays) {
		this.slas = data.airportSlas();
		List<Turn> turns = new TurnReconstructor(zones).reconstruct(data.events());
		for (Turn turn : turns) {
			turnsByAirportAndDate
				.computeIfAbsent(turn.airportCode(), unused -> new TreeMap<>())
				.computeIfAbsent(turn.arrivalDate(), unused -> new ArrayList<>())
				.add(turn);
		}
		this.turnCount = turns.size();
		this.maxRangeDays = maxRangeDays;
	}

	/** SLA definitions in source-file order. */
	public List<AirportSla> airportSlas() {
		return List.copyOf(slas.values());
	}

	/** Number of reconstructed turns held in memory. */
	public int turnCount() {
		return turnCount;
	}

	/**
	 * @throws InvalidDateRangeException if the range is reversed or longer than allowed
	 */
	public List<AirportPerformance> portfolioPerformance(LocalDate from, LocalDate to) {
		InvalidDateRangeException.requireValid(from, to, maxRangeDays);
		List<Turn> inRange = new ArrayList<>();
		for (String airportCode : turnsByAirportAndDate.keySet()) {
			inRange.addAll(turnsAt(airportCode, from, to));
		}
		return calculator.calculatePortfolio(slas, inRange, from, to);
	}

	/**
	 * @throws AirportNotFoundException  if the (case-sensitive) code has no SLA
	 * @throws InvalidDateRangeException if the range is reversed or longer than allowed
	 */
	public AirportPerformance airportPerformance(String airportCode, LocalDate from, LocalDate to) {
		AirportSla sla = slas.get(airportCode);
		if (sla == null) {
			throw new AirportNotFoundException(airportCode);
		}
		InvalidDateRangeException.requireValid(from, to, maxRangeDays);
		return calculator.calculateAirport(
			airportCode, sla.targetTurnMinutes(), turnsAt(airportCode, from, to), from, to);
	}

	private List<Turn> turnsAt(String airportCode, LocalDate from, LocalDate to) {
		NavigableMap<LocalDate, List<Turn>> byDate = turnsByAirportAndDate.get(airportCode);
		if (byDate == null) {
			return List.of();
		}
		List<Turn> result = new ArrayList<>();
		byDate.subMap(from, true, to, true).values().forEach(result::addAll);
		return result;
	}
}
