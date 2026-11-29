package uk.nhuynh.easyjet.turnperformance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Detects drift between docs/swagger/openapi.yaml and the running API: every field of
 * every real response must be documented, and every documented field must be present.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiContractDriftTest {

	private static OpenAPI api;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@BeforeAll
	static void parseSpec() {
		ParseOptions options = new ParseOptions();
		options.setResolve(true);
		api = new OpenAPIV3Parser().readLocation("docs/swagger/openapi.yaml", null, options).getOpenAPI();
	}

	@Test
	void slaResponseMatchesSpec() throws Exception {
		JsonNode body = body("/api/airports/slas");

		assertSameShape(body, schema("AirportSla"), "$", true);
	}

	@Test
	void portfolioResponseMatchesSpec() throws Exception {
		JsonNode body = body("/api/airports/performance?from=2026-08-03&to=2026-08-09");

		assertSameShape(body, schema("PortfolioPerformance"), "$", false);
	}

	@Test
	void airportDetailResponseMatchesSpec() throws Exception {
		JsonNode body = body("/api/airports/LGW/performance?from=2026-08-03&to=2026-08-09");

		assertSameShape(body, schema("AirportPerformanceDetail"), "$", false);
	}

	private JsonNode body(String url) throws Exception {
		String json = mockMvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(json);
	}

	private static Schema<?> schema(String name) {
		return api.getComponents().getSchemas().get(name);
	}

	private void assertSameShape(JsonNode node, Schema<?> schema, String path, boolean arrayOfItems) {
		if (arrayOfItems) {
			assertThat(node.isArray()).as(path + " is an array").isTrue();
			assertThat(node.size()).as(path + " is not empty").isPositive();
			node.forEach(item -> assertSameShape(item, schema, path + "[]", false));
			return;
		}
		Map<String, Schema<?>> properties = properties(schema);
		assertThat(fieldNames(node)).as("fields at " + path).isEqualTo(new TreeSet<>(properties.keySet()));
		properties.forEach((name, propertySchema) -> {
			JsonNode child = node.get(name);
			Schema<?> resolved = resolve(propertySchema);
			if ("array".equals(resolved.getType()) && child.size() > 0) {
				child.forEach(item -> assertSameShape(item, resolve(resolved.getItems()), path + "." + name + "[]", false));
			}
		});
	}

	/** Properties of a schema, merging allOf parts. */
	private Map<String, Schema<?>> properties(Schema<?> schema) {
		Map<String, Schema<?>> merged = new LinkedHashMap<>();
		if (schema.getAllOf() != null) {
			for (Schema<?> part : schema.getAllOf()) {
				merged.putAll(properties(resolve(part)));
			}
		}
		if (schema.getProperties() != null) {
			for (String name : schema.getProperties().keySet()) {
				Schema<?> property = schema.getProperties().get(name);
				merged.put(name, property);
			}
		}
		return merged;
	}

	private Schema<?> resolve(Schema<?> schema) {
		if (schema.get$ref() != null) {
			String name = schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1);
			return schema(name);
		}
		return schema;
	}

	private static Set<String> fieldNames(JsonNode node) {
		List<String> names = new ArrayList<>();
		node.propertyNames().forEach(names::add);
		return new TreeSet<>(names);
	}
}
