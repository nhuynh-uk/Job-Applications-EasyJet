package uk.nhuynh.easyjet.turnperformance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;

/**
 * Documentation check: the OpenAPI spec is valid and its field names match the
 * supplied API contract that the React client relies on.
 */
class OpenApiSpecTest {

	private static OpenAPI api;

	@BeforeAll
	static void parseSpec() {
		ParseOptions options = new ParseOptions();
		options.setResolve(true);
		SwaggerParseResult result = new OpenAPIV3Parser().readLocation("docs/swagger/openapi.yaml", null, options);
		assertThat(result.getMessages()).as("spec validation messages").isEmpty();
		api = result.getOpenAPI();
	}

	@Test
	void describesExactlyTheThreeGetEndpoints() {
		assertThat(api.getPaths().keySet()).containsExactlyInAnyOrder(
			"/api/airports/slas",
			"/api/airports/performance",
			"/api/airports/{airportCode}/performance");
		api.getPaths().values().forEach(item ->
			assertThat(item.readOperationsMap()).containsOnlyKeys(PathItem.HttpMethod.GET));
	}

	@Test
	void performanceEndpointsRequireInclusiveDateRange() {
		for (String path : new String[] {"/api/airports/performance", "/api/airports/{airportCode}/performance"}) {
			Operation get = api.getPaths().get(path).getGet();
			assertThat(get.getParameters()).filteredOn(p -> "query".equals(p.getIn()))
				.extracting("name", "required")
				.containsExactlyInAnyOrder(tuple("from", true), tuple("to", true));
			assertThat(get.getResponses()).containsKeys("200", "400");
		}
		assertThat(api.getPaths().get("/api/airports/{airportCode}/performance").getGet().getResponses())
			.containsKey("404");
	}

	@Test
	void schemasMatchTheSuppliedApiContractFieldNames() {
		assertThat(properties("AirportSla")).containsExactlyInAnyOrder("airportCode", "targetTurnMinutes");
		assertThat(properties("DailyPerformance")).containsExactlyInAnyOrder(
			"date", "turnCount", "averageTurnMinutes", "slaCompliancePercentage");
		assertThat(properties("AirportSummary")).containsExactlyInAnyOrder(
			"airportCode", "turnCount", "averageTurnMinutes", "turnsMeetingSla", "turnsMissingSla",
			"slaCompliancePercentage", "dailyPerformance");
		assertThat(properties("PortfolioPerformance")).containsExactlyInAnyOrder("from", "to", "airports");
		assertThat(properties("Turn")).containsExactlyInAnyOrder(
			"flightNumber", "arrivalDateTime", "departureDateTime", "totalTurnMinutes", "slaTargetMinutes",
			"metSla", "operations");
		assertThat(properties("Operation")).containsExactlyInAnyOrder(
			"eventType", "startedAt", "completedAt", "durationMinutes");
	}

	@Test
	void airportDetailExtendsSummaryWithRangeAndTurns() {
		Schema<?> detail = schema("AirportPerformanceDetail");
		assertThat(detail.getAllOf()).hasSize(2);
		Schema<?> extension = detail.getAllOf().get(1);
		assertThat(propertyNames(extension)).containsExactlyInAnyOrder("from", "to", "turns");
	}

	private static Set<String> properties(String schemaName) {
		return propertyNames(schema(schemaName));
	}

	private static Schema<?> schema(String schemaName) {
		return api.getComponents().getSchemas().get(schemaName);
	}

	private static Set<String> propertyNames(Schema<?> schema) {
		return new TreeSet<>(schema.getProperties().keySet());
	}
}
