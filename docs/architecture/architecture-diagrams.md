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

Dependencies point downwards; `domain` depends on nothing. `service` knows nothing
about HTTP, and `loader` knows nothing about calculations.

```mermaid
flowchart TD
    subgraph api["api - HTTP only"]
        controller["AirportController"]
        responses["Response records"]
        advice["ApiExceptionHandler<br/>RFC 9457 problems"]
    end
    subgraph service["service - application logic"]
        tps["TurnPerformanceService<br/>holds turns in memory"]
        recon["TurnReconstructor"]
        calc["PerformanceCalculator<br/>pure functions"]
    end
    subgraph loader["loader - startup input"]
        parser["TurnDataParser"]
        loaderc["TurnDataLoader"]
        loaded[("LoadedTurnData bean<br/>created once")]
        validator["TurnLifecycleValidator"]
    end
    subgraph domain["domain - plain records"]
        records["TurnEvent, AirportSla,<br/>Turn, TurnOperation"]
    end
    config["config<br/>AppProperties, WebConfig (CORS, API key,<br/>rate limit), time zones, TurnDataConfig"]

    controller --> tps
    controller --> responses
    advice -.-> controller
    tps --> recon
    tps --> calc
    tps --> loaded
    loaderc --> loaded
    loaderc --> parser
    loaderc --> validator
    validator --> recon
    recon --> records
    calc --> records
    parser --> records
    config -.-> controller
    config -.-> loaderc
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
