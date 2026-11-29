package uk.nhuynh.easyjet.turnperformance.loader;

import module java.base;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import uk.nhuynh.easyjet.turnperformance.config.AppProperties;
import uk.nhuynh.easyjet.turnperformance.domain.AirportSla;
import uk.nhuynh.easyjet.turnperformance.domain.TurnEvent;

@Component
public class TurnDataLoader {

	private final AppProperties appProperties;
	private final TurnDataParser turnDataParser;

	private LoadedTurnData loadedTurnData;

	public TurnDataLoader(AppProperties appProperties, TurnDataParser turnDataParser) {
		this.appProperties = appProperties;
		this.turnDataParser = turnDataParser;
	}

	@PostConstruct
	void loadAtStartup() {
		Path slasPath = Path.of(appProperties.getData().getSlasPath());
		Path eventsPath = Path.of(appProperties.getData().getEventsPath());

		Map<String, AirportSla> slas = turnDataParser.parseAirportSlas(slasPath);
		List<TurnEvent> parsedEvents = turnDataParser.parseTurnEvents(eventsPath);
		List<TurnEvent> deduplicatedEvents = turnDataParser.deduplicateByEventId(parsedEvents);

		this.loadedTurnData = new LoadedTurnData(slas, deduplicatedEvents);
	}

	public LoadedTurnData getLoadedTurnData() {
		return loadedTurnData;
	}
}
