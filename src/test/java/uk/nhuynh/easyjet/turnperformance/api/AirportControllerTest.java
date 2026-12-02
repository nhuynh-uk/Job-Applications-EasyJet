package uk.nhuynh.easyjet.turnperformance.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import uk.nhuynh.easyjet.turnperformance.application.AirportNotFoundException;
import uk.nhuynh.easyjet.turnperformance.application.TurnPerformanceService;
import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.EventType;
import uk.nhuynh.easyjet.turnperformance.domain.performance.AirportPerformance;
import uk.nhuynh.easyjet.turnperformance.domain.performance.DailyPerformance;
import uk.nhuynh.easyjet.turnperformance.domain.performance.InvalidDateRangeException;
import uk.nhuynh.easyjet.turnperformance.domain.performance.OperationResult;
import uk.nhuynh.easyjet.turnperformance.domain.performance.TurnResult;

/** Contract tests: JSON field names and types against docs/reference/contracts/api-contract.md. */
@WebMvcTest(AirportController.class)
class AirportControllerTest {

	private static final LocalDate FROM = LocalDate.parse("2026-08-03");
	private static final LocalDate TO = LocalDate.parse("2026-08-09");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TurnPerformanceService service;

	@Test
	void slasMatchContractShape() throws Exception {
		given(service.airportSlas()).willReturn(List.of(new AirportSla("LGW", 40), new AirportSla("LTN", 35)));

		mockMvc.perform(get("/api/airports/slas"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].airportCode").value("LGW"))
			.andExpect(jsonPath("$[0].targetTurnMinutes").value(40))
			.andExpect(jsonPath("$[1].airportCode").value("LTN"))
			.andExpect(jsonPath("$[0].length()").value(2));
	}

	@Test
	void portfolioMatchesContractShape() throws Exception {
		given(service.portfolioPerformance(FROM, TO)).willReturn(List.of(performance()));

		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.from").value("2026-08-03"))
			.andExpect(jsonPath("$.to").value("2026-08-09"))
			.andExpect(jsonPath("$.airports[0].airportCode").value("LGW"))
			.andExpect(jsonPath("$.airports[0].turnCount").value(28))
			.andExpect(jsonPath("$.airports[0].averageTurnMinutes").value(35.4))
			.andExpect(jsonPath("$.airports[0].turnsMeetingSla").value(24))
			.andExpect(jsonPath("$.airports[0].turnsMissingSla").value(4))
			.andExpect(jsonPath("$.airports[0].slaCompliancePercentage").value(85.7))
			.andExpect(jsonPath("$.airports[0].dailyPerformance[0].date").value("2026-08-03"))
			.andExpect(jsonPath("$.airports[0].dailyPerformance[0].turnCount").value(4))
			.andExpect(jsonPath("$.airports[0].dailyPerformance[0].averageTurnMinutes").value(36.5))
			.andExpect(jsonPath("$.airports[0].dailyPerformance[0].slaCompliancePercentage").value(75.0))
			// summary only: no per-turn detail on the portfolio endpoint
			.andExpect(jsonPath("$.airports[0].turns").doesNotExist())
			.andExpect(jsonPath("$.airports[0].length()").value(7));
	}

	@Test
	void portfolioWithNoTurnsReturnsEmptyAirports() throws Exception {
		given(service.portfolioPerformance(FROM, TO)).willReturn(List.of());

		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.airports").isArray())
			.andExpect(jsonPath("$.airports").isEmpty());
	}

	@Test
	void airportDetailMatchesContractShape() throws Exception {
		given(service.airportPerformance("LGW", FROM, TO)).willReturn(performance());

		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.airportCode").value("LGW"))
			.andExpect(jsonPath("$.from").value("2026-08-03"))
			.andExpect(jsonPath("$.to").value("2026-08-09"))
			.andExpect(jsonPath("$.turnCount").value(28))
			.andExpect(jsonPath("$.dailyPerformance[0].date").value("2026-08-03"))
			.andExpect(jsonPath("$.turns[0].flightNumber").value("EZY8101"))
			.andExpect(jsonPath("$.turns[0].arrivalDateTime").value("2026-08-03T06:02:00"))
			.andExpect(jsonPath("$.turns[0].departureDateTime").value("2026-08-03T06:36:00"))
			.andExpect(jsonPath("$.turns[0].totalTurnMinutes").value(34.0))
			.andExpect(jsonPath("$.turns[0].slaTargetMinutes").value(40))
			.andExpect(jsonPath("$.turns[0].metSla").value(true))
			.andExpect(jsonPath("$.turns[0].operations[0].eventType").value("aircraftUnloading"))
			.andExpect(jsonPath("$.turns[0].operations[0].startedAt").value("2026-08-03T06:04:00"))
			.andExpect(jsonPath("$.turns[0].operations[0].completedAt").value("2026-08-03T06:10:00"))
			.andExpect(jsonPath("$.turns[0].operations[0].durationMinutes").value(6.0))
			.andExpect(jsonPath("$.length()").value(10));
	}

	@Test
	void unknownAirportIs404ProblemDetail() throws Exception {
		given(service.airportPerformance(any(), any(), any())).willThrow(new AirportNotFoundException("XXX"));

		mockMvc.perform(get("/api/airports/XXX/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(404))
			.andExpect(jsonPath("$.detail").value("Unknown airport code 'XXX'"));
	}

	@Test
	void reversedRangeIs400ForBothPerformanceEndpoints() throws Exception {
		given(service.portfolioPerformance(any(), any())).willThrow(InvalidDateRangeException.reversed(TO, FROM));
		given(service.airportPerformance(any(), any(), any())).willThrow(InvalidDateRangeException.reversed(TO, FROM));

		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-09").param("to", "2026-08-03"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400));
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-08-09").param("to", "2026-08-03"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void missingOrMalformedDatesAre400() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-03"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/performance").param("from", "03/08/2026").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-8-3").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-02-30").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "x").param("to", "2026-08-09"))
			.andExpect(status().isBadRequest());
	}

	private static AirportPerformance performance() {
		TurnResult turn = new TurnResult(
			"EZY8101",
			LocalDateTime.parse("2026-08-03T06:02:00"),
			LocalDateTime.parse("2026-08-03T06:36:00"),
			new BigDecimal("34.0"),
			40,
			true,
			List.of(new OperationResult(
				EventType.aircraftUnloading,
				LocalDateTime.parse("2026-08-03T06:04:00"),
				LocalDateTime.parse("2026-08-03T06:10:00"),
				new BigDecimal("6.0"))));
		return new AirportPerformance(
			"LGW", 28, new BigDecimal("35.4"), 24, 4, new BigDecimal("85.7"),
			List.of(new DailyPerformance(FROM, 4, new BigDecimal("36.5"), new BigDecimal("75.0"))),
			List.of(turn));
	}
}
