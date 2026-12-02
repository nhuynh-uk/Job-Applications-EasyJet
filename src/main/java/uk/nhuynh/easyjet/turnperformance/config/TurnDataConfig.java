package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import java.nio.file.Path;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import uk.nhuynh.easyjet.turnperformance.application.TurnPerformanceService;
import uk.nhuynh.easyjet.turnperformance.domain.AirportTimeZones;
import uk.nhuynh.easyjet.turnperformance.domain.LoadedTurnData;
import uk.nhuynh.easyjet.turnperformance.ingest.TurnDataLoader;
import uk.nhuynh.easyjet.turnperformance.ingest.TurnDataParser;
import uk.nhuynh.easyjet.turnperformance.ingest.TurnLifecycleValidator;

/**
 * Wires the data pipeline from {@link AppProperties}, so the loader and the service receive
 * plain values and never depend on configuration classes. The validated source data is an
 * immutable bean, created once; a load failure stops startup.
 */
@Configuration
public class TurnDataConfig {

	@Bean
	public TurnDataLoader turnDataLoader(
		AppProperties properties,
		TurnDataParser parser,
		TurnLifecycleValidator validator
	) {
		AppProperties.Data data = properties.getData();
		return new TurnDataLoader(Path.of(data.getSlasPath()), Path.of(data.getEventsPath()), parser, validator);
	}

	@Bean
	public LoadedTurnData loadedTurnData(TurnDataLoader loader) {
		return loader.load();
	}

	@Bean
	public TurnPerformanceService turnPerformanceService(
		LoadedTurnData data,
		AirportTimeZones zones,
		AppProperties properties
	) {
		return new TurnPerformanceService(data, zones, properties.getApi().getMaxRangeDays());
	}
}
