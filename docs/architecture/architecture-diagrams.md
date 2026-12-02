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

**Reading the diagram**
- The dashboard is the supplied app, unchanged. The backend fits its contract, not the reverse.
- Only the browser origins listed in `app.cors.allowed-origins` can call the API (the Vite address by
  default), and only with `GET` and `OPTIONS`.
- The files are an input, not a database. They are read once, never written, and a load failure stops
  startup ([ADR-004](decisions/ADR-004-fail-fast-on-invalid-data.md)).
- What is deliberately missing: a database, a queue and an authentication service. The optional API key
  and the rate limit run inside the service; real authentication belongs at a gateway. The streaming
  alternative is in [FROM_FILE_TO_STREAM.md](../FROM_FILE_TO_STREAM.md).
- The ports are defaults and can be overridden (`server.port`).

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
        filter["api.web<br/>RequestIdFilter, RateLimitInterceptor,<br/>ApiKeyInterceptor, ActuatorApiKeyFilter,<br/>SingleValuedParametersInterceptor, LogSafe"]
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

**Reading the diagram**
- **Why `config` has so many arrows:** it is the only place that knows the concrete classes, because it
  wires them together. Nothing depends on `config` except the main class, so it cannot create a cycle.
- **Why `ingest` points at `domain.performance`:** the startup validator calls `TurnReconstructor`, the
  same code the calculation uses, so loading and calculating cannot disagree about what a valid turn is.
- **Why `api.error` points at `api.web`:** problem documents reuse the request id and the log-safe
  formatting. `api.web` itself depends on no other project package, so it could be lifted out whole.
- **What `domain` does not know:** Spring, HTTP, files and the other packages. That is why the calculator
  is plain Java and cheap to test.
- **Where the rules live:** each rule above is a named test in `ArchitectureTest`, for example
  `domainDependsOnlyOnTheJdk` and `apiWebDependsOnNoOtherProjectPackage`.

## 3. Startup: load, validate, reconstruct

```mermaid
flowchart TD
    ev[("turn-events.json")] --> parse
    sla[("airport-slas.md")] --> parseSla

    parseSla["Parse SLA table<br/>unparseable or non-positive row stops startup"]
    parse["Parse events<br/>blank field, unknown event type or state,<br/>or unparseable timestamp stops startup"]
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

    recon["TurnReconstructor<br/>resolve each time in its airport's zone,<br/>group by flight + airport,<br/>sort by time, split at departure"]
    recon --> lifecycle{"Complete valid<br/>lifecycle?"}
    lifecycle -- "no" --> failLife["Fail startup naming<br/>flight, airport and rule<br/>(or the time that cannot be resolved)"]
    lifecycle -- "yes" --> turns[("140 turns in memory")]
```

**Reading the diagram**
- **Every diamond ends in a named failure except one.** Only an identical repeat is tolerated, and it is
  logged with a count and sample IDs, not hidden ([ADR-002](decisions/ADR-002-duplicate-events.md)).
  Everything else stops startup, which is the fail-fast choice in
  [ADR-004](decisions/ADR-004-fail-fast-on-invalid-data.md).
- **The order matters.** Repeats are collapsed first, so a repeated event cannot look like a second
  lifecycle. Airports are checked next, because reconstruction needs each airport's time zone to place
  an event in time.
- **Time is resolved inside reconstruction**, by `AirportTimeZones.toZoned`. A local time that never
  existed, or happened twice, is rejected there, and an explicit offset in the source is honoured
  ([ADR-005](decisions/ADR-005-time-zones-and-daylight-saving.md)).
- **The output is immutable and indexed** by airport and arrival date, which is what lets each request
  read only the turns in its range.
- **In the code:** `TurnDataLoader.load` runs the steps; `TurnDataParser` does the parsing and
  de-duplication; `TurnLifecycleValidator` and `TurnReconstructor` do the checks.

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

In the code this is `TurnReconstructor.buildTurn`, and the same rules run at startup and per request.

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

**Reading the diagram**
- **The note is the request pipeline, in order:** `RequestIdFilter` (gives every request an id, returned
  in `X-Request-Id`), CORS, the per-client rate limit, the optional API key, then the check for repeated
  parameters. A request can be refused at any of these before the controller runs.
- **Every error is the same shape.** All the failure points above become RFC 9457 problem documents
  carrying the same request id, which also appears in the logs
  ([ADR-007](decisions/ADR-007-api-input-and-error-rules.md)).
- **The service does no I/O.** It looks up turns by airport and date range from memory, and the
  calculator is a pure function over them.
- **Rounding happens last.** Averages and SLA comparisons use exact durations, and each published value
  is rounded once ([ADR-006](decisions/ADR-006-calculation-and-rounding.md)).
- **Not drawn:** a date range over the configured limit is a `400`, responses carry an `ETag` and
  `Cache-Control: no-cache`, so an unchanged response is a `304`, and the actuator health and metrics
  endpoints bypass the controller (metrics need the key when keys are set).
