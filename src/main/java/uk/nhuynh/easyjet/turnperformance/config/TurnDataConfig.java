package uk.nhuynh.easyjet.turnperformance.config;

import module java.base;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import uk.nhuynh.easyjet.turnperformance.loader.LoadedTurnData;
import uk.nhuynh.easyjet.turnperformance.loader.TurnDataLoader;

/** The validated source data is an immutable bean, created once; a load failure stops startup. */
@Configuration
public class TurnDataConfig {

	@Bean
	public LoadedTurnData loadedTurnData(TurnDataLoader loader) {
		return loader.load();
	}
}
