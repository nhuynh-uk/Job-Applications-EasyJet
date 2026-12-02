# Architecture and data-flow diagrams

Mermaid source for the diagrams in the [README](../../README.md). The API surface is
specified in [`../swagger/openapi.yaml`](../swagger/openapi.yaml); data and calculation
rules are in the [decision records](decisions/README.md).

## 1. System context

```mermaid
flowchart LR
    user([Operations user])
    subgraph client["Supplied React app (unchanged)"]
        ui["Dashboard UI<br/>Vite dev server :5173"]
    end
    subgraph backend["Spring Boot backend :8080"]
        api["REST API<br/>/api/airports/..."]
    end
    files[("Read-only static files<br/>data/turn-events.json<br/>data/airport-slas.md")]

    user --> ui
    ui -- "HTTP JSON, CORS-restricted" --> api
    files -- "read once at startup" --> backend
```

## 2. Packages and dependencies

Every arrow points downwards and there are no cycles. `config` is the composition root: it
binds the `app.*` properties and passes plain values (file paths, the maximum date range) to the
beans it creates, so only the main class depends on it. `domain` and `domain.performance` use
nothing but the JDK. `application` knows nothing about HTTP or files, `ingest` knows nothing
about the API, and `api` never reads files or configuration. `api.web` (the request-pipeline
filter and interceptors) depends on no other project package. `ArchitectureTest` (ArchUnit) fails
the build if any of these rules is broken.

```mermaid
flowchart TD
    main["TurnPerformanceBackendApplication"]
    config["config - composition root<br/>AppProperties, WebConfig, TimeZoneConfig,<br/>TurnDataConfig, ErrorResponseConfig"]
    subgraph apiLayer["api - HTTP only"]
        controller["api<br/>AirportController, response records"]
        error["api.error<br/>ApiExceptionHandler, ProblemDetailEnricher,<br/>ProblemErrorController, ProblemJsonErrorReportValve"]
        filter["api.web<br/>RequestIdFilter, RateLimitInterceptor,<br/>ApiKeyInterceptor, SingleValuedParametersInterceptor"]
    end
    application["application<br/>TurnPerformanceService (turns indexed in memory),<br/>TurnDataMetrics, AirportNotFoundException"]
    ingest["ingest - startup input<br/>TurnDataLoader, TurnDataParser,<br/>TurnLifecycleValidator"]
    subgraph domainLayer["domain - plain Java, no Spring"]
        performance["domain.performance<br/>TurnReconstructor, PerformanceCalculator,<br/>result records, InvalidDateRangeException"]
        domain["domain<br/>TurnEvent, AirportSla, AirportTimeZones,<br/>Turn, TurnOperation, LoadedTurnData"]
    end

    main --> config
    config --> filter
    config --> error
    config --> application
    config --> ingest
    config --> domain
    controller --> application
    controller --> performance
    controller --> domain
    error --> filter
    error --> application
    error --> performance
    application --> performance
    application --> domain
    ingest --> performance
    ingest --> domain
    performance --> domain
```

## 3. Startup: load, validate, reconstruct

```mermaid
flowchart TD
    ev[("turn-events.json")] --> parse
    sla[("airport-slas.md")] --> parseSla

    parseSla["Parse SLA table<br/>unparseable or non-positive row stops startup"]
    parse["Parse events<br/>blank field, unknown enum or<br/>timezone offset stops startup"]
    parse --> dedupe

    dedupe{"Same eventId<br/>repeated?"}
    dedupe -- "identical" --> collapse["Keep first, log WARN<br/>with count and sample IDs"]
    dedupe -- "fields differ" --> failDup["Fail startup<br/>conflicting duplicate"]
    dedupe -- "unique" --> unique
    collapse --> unique["1,400 unique events"]

    unique --> airports{"Every airport has an SLA<br/>and a time zone?"}
    parseSla --> airports
    airports -- "no" --> failAirport["Fail startup"]
    airports -- "yes" --> recon

    recon["TurnReconstructor<br/>group by flight + airport,<br/>sort by time, split at departure"]
    recon --> lifecycle{"Complete valid<br/>lifecycle?"}
    lifecycle -- "no" --> failLife["Fail startup naming<br/>flight, airport and rule"]
    lifecycle -- "yes" --> turns[("140 turns in memory")]
```

## 4. Turn lifecycle (expected order, as the brief describes it)

```mermaid
stateDiagram-v2
    [*] --> Arrived: aircraftArrival COMPLETED
    Arrived --> Unloading: aircraftUnloading STARTED
    Unloading --> Cleaning: aircraftUnloading COMPLETED then aircraftCleaning STARTED
    Cleaning --> Loading: aircraftCleaning COMPLETED then aircraftLoading STARTED
    Loading --> Preparing: aircraftLoading COMPLETED then departurePreparation STARTED
    Preparing --> Departed: departurePreparation COMPLETED then aircraftDeparture COMPLETED
    Departed --> [*]: turn built, reported on arrival date
```

The diagram shows the order the brief describes, and the order every turn in the supplied data
follows. The reconstructor checks less than that. After sorting by time, it enforces:
- the turn opens with a completed arrival and closes with a completed departure, so every operation
  falls inside that window;
- each operation has exactly one `STARTED` and one `COMPLETED` event;
- an operation's completion is not before its own start.

It does **not** enforce the order between operations, so overlapping operations (for example,
cleaning starting before unloading completes) are accepted. See
[ADR-003](decisions/ADR-003-turn-identity-and-lifecycle.md).

## 5. Request: airport performance

```mermaid
sequenceDiagram
    participant UI as React client
    participant API as AirportController
    participant SVC as TurnPerformanceService
    participant CALC as PerformanceCalculator

    UI->>API: GET /api/airports/LGW/performance?from=&to=
    Note over UI,API: Before the controller: request id, CORS, rate limit (429),<br/>API key if configured (401), repeated parameters (400)
    API->>API: bind from and to (400 if missing or malformed)
    API->>SVC: airportPerformance(LGW, from, to)
    SVC->>SVC: unknown code is 404, from after to is 400
    SVC->>CALC: calculateAirport(LGW, target, turns, from, to)
    CALC->>CALC: filter by arrival date, evaluate turns, aggregate, round last
    CALC-->>SVC: AirportPerformance
    SVC-->>API: AirportPerformance
    API-->>UI: 200 JSON, empty collections if no turns
```
