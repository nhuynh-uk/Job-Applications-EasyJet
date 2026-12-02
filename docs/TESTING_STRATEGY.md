# Testing strategy

The aim is to prove the numbers are right and the contract holds, not to chase coverage. The most
important idea: **expected values come from an independent oracle, not from the code under test.**

## Run it

```bash
./gradlew clean build                         # Windows: gradlew.bat clean build
python3 -m unittest discover -s scripts       # tests for the CI and analysis scripts
```

`./gradlew clean build` runs the backend tests, the 80% coverage gate and the quality checks. The
current test count and coverage are in the build output and the latest CI run (the JaCoCo report is
attached to each run as `backend-reports`); they aren't repeated here so this page can't go stale. For the supplied frontend's own checks, see
[FRONTEND_INTEGRATION.md](FRONTEND_INTEGRATION.md#frontend-checks).

## Layers

| Layer | What it proves | Examples |
|---|---|---|
| Unit: domain | Reconstruction, lifecycle rules, time zones, rounding and SLA boundaries | `TurnReconstructorTest`, `AirportTimeZonesTest`, `PerformanceCalculatorTest` |
| Unit: input | Parsing, duplicate handling, strict SLA parsing, offsets | `TurnDataParserTest` |
| Contract | JSON field names and types match the supplied API contract | `AirportControllerTest` (`@WebMvcTest`) |
| Drift | The OpenAPI file matches the real responses; a renamed field fails the build | `OpenApiContractDriftTest`, `OpenApiSpecTest` |
| Integration | The real wiring and real data produce the oracle's numbers | `AirportApiIntegrationTest` |
| Data pinning | The supplied file still has the audited properties | `SuppliedDataQualityTest` |
| Errors and edge HTTP | Problem documents everywhere, no leakage, CORS, rate limit, API key, request ids | `ApiErrorHandlingTest`, `ContainerErrorResponseTest` (raw sockets), `CorsIntegrationTest`, `ObservabilityIntegrationTest` |
| Architecture | Package dependencies match the documented layering: no cycles, `domain` is plain Java, only the main class uses `config`, `api.web` depends on no other project package | `ArchitectureTest` (ArchUnit) |
| Scripts | Licence checker, release metadata, required-check drift, data findings | `scripts/test_*.py` |
| Browser | The supplied dashboard works against the running backend | Manual headless-Chrome walk-through (see [FRONTEND_INTEGRATION.md](FRONTEND_INTEGRATION.md)) |

## Techniques worth calling out

- **Independent oracle.** `scripts/analyse_turn_data.py` recomputes everything from the raw JSON
  with no shared code. The integration tests assert its values (for example LGW: 28 turns, 27 met,
  34.8 minutes, 96.4%).
- **Boundary and trap cases.** These include:
  - a turn exactly on target, and one second either side of it;
  - 34m03s, to catch binary rounding;
  - averaging rounded values, to prove it would be wrong;
  - DST gaps and overlaps;
  - midnight arrivals, and inclusive range ends.
- **Mutation-checked guards.** For important guards (the Tomcat error valve, the drift test, the
  required-check test, the licence checker, the architecture test), the code was removed, the input
  broken or a forbidden dependency added to confirm the test fails.
- **Coverage as a floor, not a goal.** The build fails below 80% line coverage. In practice the
  only uncovered lines are the Spring Boot `main` method; the JaCoCo report shows the exact figures.

## Not done yet

- **Automated browser end-to-end test** (Playwright smoke, planned as delivery story 22); the
  dashboard was checked by hand.
- **Mutation testing with PIT** across the codebase; spot checks only so far.
- **Load testing.** At this data size the API answers in milliseconds, so it would matter only once
  the data is a live feed.
