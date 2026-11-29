package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import uk.nhuynh.easyjet.turnperformance.config.AppProperties;
import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

@Component
public class TurnDataLoader {

	private static final Logger log = LoggerFactory.getLogger(TurnDataLoader.class);

	private final AppProperties appProperties;
	private final TurnDataParser turnDataParser;
	private final TurnLifecycleValidator turnLifecycleValidator;

	private LoadedTurnData loadedTurnData;

	public TurnDataLoader(
		AppProperties appProperties,
		TurnDataParser turnDataParser,
		TurnLifecycleValidator turnLifecycleValidator
	) {
		this.appProperties = appProperties;
		this.turnDataParser = turnDataParser;
		this.turnLifecycleValidator = turnLifecycleValidator;
	}

	@PostConstruct
	void loadAtStartup() {
		Path slasPath = Path.of(appProperties.getData().getSlasPath());
		Path eventsPath = Path.of(appProperties.getData().getEventsPath());

		try {
			Map<String, AirportSla> slas = turnDataParser.parseAirportSlas(slasPath);
			List<TurnEvent> parsedEvents = turnDataParser.parseTurnEvents(eventsPath);
			List<TurnEvent> deduplicatedEvents = turnDataParser.deduplicateByEventId(parsedEvents);
			List<String> repeatedEventIds = turnDataParser.repeatedEventIds(parsedEvents);
			if (!repeatedEventIds.isEmpty()) {
				log.warn(
					"Collapsed {} identical repeated event records covering {} eventIds (source file unchanged). "
						+ "First eventIds: {}",
					parsedEvents.size() - deduplicatedEvents.size(),
					repeatedEventIds.size(),
					repeatedEventIds.stream().limit(10).toList()
				);
			}
			turnLifecycleValidator.validate(deduplicatedEvents, slas.keySet());

			this.loadedTurnData = new LoadedTurnData(slas, deduplicatedEvents);
			log.info(
				"Loaded turn data at startup: slas={}, rawEvents={}, deduplicatedEvents={}, slasPath={}, eventsPath={}",
				slas.size(),
				parsedEvents.size(),
				deduplicatedEvents.size(),
				slasPath,
				eventsPath
			);
		} catch (RuntimeException exception) {
			log.error("Failed to load turn data at startup. slasPath={}, eventsPath={}", slasPath, eventsPath, exception);
			throw exception;
		}
	}

	public LoadedTurnData getLoadedTurnData() {
		if (loadedTurnData == null) {
			throw new IllegalStateException("Turn data has not been loaded yet.");
		}
		return loadedTurnData;
	}
}
