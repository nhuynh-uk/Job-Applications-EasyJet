package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import uk.nhuynh.easyjet.turnperformance.loader.LoadedTurnData;
import uk.nhuynh.easyjet.turnperformance.service.TurnPerformanceService;

/**
 * Data-quality gauges, visible at {@code /actuator/metrics/turnperformance.*}. They make the
 * collapsed duplicate records (and any change in them after a data refresh) observable
 * without reading startup logs.
 */
@Component
public class TurnDataMetrics {

	public TurnDataMetrics(MeterRegistry registry, LoadedTurnData data, TurnPerformanceService service) {
		Gauge.builder("turnperformance.events.raw", data::rawEventCount)
			.description("Event records in the source file").register(registry);
		Gauge.builder("turnperformance.events.unique", () -> data.events().size())
			.description("Events after collapsing identical repeats").register(registry);
		Gauge.builder("turnperformance.events.collapsed.duplicates", data::collapsedDuplicateCount)
			.description("Identical repeated event records collapsed at load").register(registry);
		Gauge.builder("turnperformance.turns", service::turnCount)
			.description("Reconstructed turns held in memory").register(registry);
	}
}
