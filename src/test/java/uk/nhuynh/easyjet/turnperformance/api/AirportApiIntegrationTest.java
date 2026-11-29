package uk.nhuynh.easyjet.turnperformance.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * End-to-end over the real application wiring and the supplied data. Expected values
 * were computed independently of the Java code (see docs: source data audit) and
 * hand-checked.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AirportApiIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void slasForAllFiveAirportsInSourceOrder() throws Exception {
		mockMvc.perform(get("/api/airports/slas"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(5)))
			.andExpect(jsonPath("$[*].airportCode").value(contains("LGW", "LTN", "MAN", "BRS", "AMS")))
			.andExpect(jsonPath("$[*].targetTurnMinutes").value(contains(40, 35, 42, 38, 45)));
	}

	@Test
	void portfolioTotalsReconcileWithHandCheckedValues() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.airports[*].airportCode").value(contains("AMS", "BRS", "LGW", "LTN", "MAN")))
			.andExpect(jsonPath("$.airports[*].turnCount").value(contains(28, 28, 28, 28, 28)))
			.andExpect(jsonPath("$.airports[*].turnsMeetingSla").value(contains(28, 24, 27, 13, 28)))
			.andExpect(jsonPath("$.airports[*].turnsMissingSla").value(contains(0, 4, 1, 15, 0)))
			.andExpect(jsonPath("$.airports[*].averageTurnMinutes").value(contains(35.0, 34.9, 34.8, 35.1, 35.3)))
			.andExpect(jsonPath("$.airports[*].slaCompliancePercentage")
				.value(contains(100.0, 85.7, 96.4, 46.4, 100.0)))
			// BRS is airports[1]; check its first day by hand
			.andExpect(jsonPath("$.airports[1].airportCode").value("BRS"))
			.andExpect(jsonPath("$.airports[1].dailyPerformance", hasSize(7)))
			.andExpect(jsonPath("$.airports[1].dailyPerformance[0].date").value("2026-08-03"))
			.andExpect(jsonPath("$.airports[1].dailyPerformance[0].turnCount").value(4))
			.andExpect(jsonPath("$.airports[1].dailyPerformance[0].averageTurnMinutes").value(36.8))
			.andExpect(jsonPath("$.airports[1].dailyPerformance[0].slaCompliancePercentage").value(75.0));
	}

	@Test
	void portfolioRangeIsInclusiveAndCanBeASingleDay() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-03").param("to", "2026-08-03"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.airports[*].turnCount").value(contains(4, 4, 4, 4, 4)));
	}

	@Test
	void validRangeWithNoTurnsReturnsEmptyAirports() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-09-01").param("to", "2026-09-07"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.from").value("2026-09-01"))
			.andExpect(jsonPath("$.to").value("2026-09-07"))
			.andExpect(jsonPath("$.airports", hasSize(0)));
	}

	@Test
	void airportDetailMatchesSummaryAndHandCheckedFirstTurn() throws Exception {
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-08-03").param("to", "2026-08-09"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.airportCode").value("LGW"))
			.andExpect(jsonPath("$.turnCount").value(28))
			.andExpect(jsonPath("$.turnsMeetingSla").value(27))
			.andExpect(jsonPath("$.turnsMissingSla").value(1))
			.andExpect(jsonPath("$.averageTurnMinutes").value(34.8))
			.andExpect(jsonPath("$.slaCompliancePercentage").value(96.4))
			.andExpect(jsonPath("$.dailyPerformance", hasSize(7)))
			.andExpect(jsonPath("$.dailyPerformance[0].date").value("2026-08-03"))
			.andExpect(jsonPath("$.dailyPerformance[0].turnCount").value(4))
			.andExpect(jsonPath("$.dailyPerformance[0].averageTurnMinutes").value(33.0))
			.andExpect(jsonPath("$.dailyPerformance[0].slaCompliancePercentage").value(100.0))
			.andExpect(jsonPath("$.turns", hasSize(28)))
			// first LGW turn, checked by hand against turn-events.json: 06:02 -> 06:33 = 31 min
			.andExpect(jsonPath("$.turns[0].flightNumber").value("EZY8101"))
			.andExpect(jsonPath("$.turns[0].arrivalDateTime").value("2026-08-03T06:02:00"))
			.andExpect(jsonPath("$.turns[0].departureDateTime").value("2026-08-03T06:33:00"))
			.andExpect(jsonPath("$.turns[0].totalTurnMinutes").value(31.0))
			.andExpect(jsonPath("$.turns[0].slaTargetMinutes").value(40))
			.andExpect(jsonPath("$.turns[0].metSla").value(true))
			.andExpect(jsonPath("$.turns[0].operations[*].eventType").value(contains(
				"aircraftUnloading", "aircraftCleaning", "aircraftLoading", "departurePreparation")))
			.andExpect(jsonPath("$.turns[0].operations[*].durationMinutes").value(contains(6.0, 4.0, 10.0, 4.0)))
			.andExpect(jsonPath("$.turns[0].operations[0].startedAt").value("2026-08-03T06:04:00"))
			.andExpect(jsonPath("$.turns[0].operations[0].completedAt").value("2026-08-03T06:10:00"));
	}

	@Test
	void airportDetailHonoursSubRangeAndEmptyRange() throws Exception {
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-08-03").param("to", "2026-08-05"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.turnCount").value(12))
			.andExpect(jsonPath("$.dailyPerformance", hasSize(3)));

		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-09-01").param("to", "2026-09-07"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.turnCount").value(0))
			.andExpect(jsonPath("$.turnsMeetingSla").value(0))
			.andExpect(jsonPath("$.turnsMissingSla").value(0))
			.andExpect(jsonPath("$.averageTurnMinutes").value(0.0))
			.andExpect(jsonPath("$.slaCompliancePercentage").value(0.0))
			.andExpect(jsonPath("$.dailyPerformance", hasSize(0)))
			.andExpect(jsonPath("$.turns", hasSize(0)));
	}

	@Test
	void unknownAndWrongCaseAirportCodesAre404() throws Exception {
		for (String code : new String[] {"XXX", "lgw", "Lgw", "LGWX"}) {
			mockMvc.perform(get("/api/airports/{code}/performance", code)
					.param("from", "2026-08-03").param("to", "2026-08-09"))
				.andExpect(status().isNotFound());
		}
	}

	@Test
	void reversedAndMalformedRangesAre400() throws Exception {
		mockMvc.perform(get("/api/airports/performance").param("from", "2026-08-09").param("to", "2026-08-03"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-08-09").param("to", "2026-08-03"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/performance").param("from", "nope").param("to", "2026-08-03"))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/airports/LGW/performance").param("from", "2026-08-03"))
			.andExpect(status().isBadRequest());
	}
}
