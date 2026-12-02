package uk.nhuynh.easyjet.turnperformance;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/**
 * Enforces the package dependencies described in {@code docs/architecture/architecture-diagrams.md}:
 * {@code config} is the composition root, {@code api}, {@code application} and {@code ingest}
 * depend only on the domain, {@code api.web} depends on no other project package, and the domain
 * depends on nothing but the JDK.
 */
class ArchitectureTest {

	private static final String ROOT = "uk.nhuynh.easyjet.turnperformance";
	private static final String API = ROOT + ".api..";
	private static final String APPLICATION = ROOT + ".application..";
	private static final String CONFIG = ROOT + ".config..";
	private static final String DOMAIN = ROOT + ".domain..";
	private static final String INGEST = ROOT + ".ingest..";
	private static final String WEB = ROOT + ".api.web..";

	private static final JavaClasses MAIN_CLASSES = new ClassFileImporter()
		.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
		.importPackages(ROOT);

	@Test
	void topLevelPackagesAreFreeOfCycles() {
		slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(MAIN_CLASSES);
	}

	@Test
	void subPackagesAreFreeOfCycles() {
		slices().matching(ROOT + ".(**)").should().beFreeOfCycles().check(MAIN_CLASSES);
	}

	@Test
	void domainDependsOnlyOnTheJdk() {
		classes().that().resideInAPackage(DOMAIN)
			.should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN)
			.check(MAIN_CLASSES);
	}

	@Test
	void onlyTheMainClassDependsOnConfig() {
		noClasses().that().resideOutsideOfPackage(CONFIG)
			.and().doNotBelongToAnyOf(TurnPerformanceBackendApplication.class)
			.should().dependOnClassesThat().resideInAPackage(CONFIG)
			.because("config is the composition root")
			.check(MAIN_CLASSES);
	}

	@Test
	void apiDoesNotReachIntoIngestOrConfig() {
		noClasses().that().resideInAPackage(API)
			.should().dependOnClassesThat().resideInAnyPackage(INGEST, CONFIG)
			.check(MAIN_CLASSES);
	}

	@Test
	void applicationDependsOnlyOnTheDomain() {
		noClasses().that().resideInAPackage(APPLICATION)
			.should().dependOnClassesThat().resideInAnyPackage(API, INGEST, CONFIG)
			.check(MAIN_CLASSES);
	}

	@Test
	void ingestDependsOnlyOnTheDomain() {
		noClasses().that().resideInAPackage(INGEST)
			.should().dependOnClassesThat().resideInAnyPackage(API, APPLICATION, CONFIG)
			.check(MAIN_CLASSES);
	}
	// Request-pipeline plumbing stays independent of business code. A one-way dependency would not
	// form a cycle, so the cycle rules above would not catch it.
	@Test
	void apiWebDependsOnNoOtherProjectPackage() {
		classes().that().resideInAPackage(WEB)
			.should().onlyDependOnClassesThat(resideOutsideOfPackage(ROOT + "..").or(resideInAPackage(WEB)))
			.check(MAIN_CLASSES);
	}
}
