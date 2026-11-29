# Initial architecture and data-flow diagrams

First lightweight version (Story 04B). Boundaries reflect ADR-001 and
`docs/ASSUMPTIONS.md`; the API surface is specified in
[`../swagger/openapi.yaml`](../swagger/openapi.yaml). Story 13 refines these for
submission. Components marked *planned* are not implemented yet.

## System context

```mermaid
flowchart LR
    user([Operations user])
    subgraph client[Supplied React app - unchanged]
        ui[Dashboard UI<br/>Vite dev server :5173]
    end
    subgraph backend[Spring Boot backend :8080]
        api[REST API]
    end
    files[(Read-only static files<br/>data/turn-events.json<br/>data/airport-slas.md)]

    user --> ui
    ui -- "HTTP JSON + CORS" --> api
    files -- "read once at startup" --> backend
```

## Data flow inside the backend

```mermaid
flowchart TD
    ev[(turn-events.json)] --> loader
    sla[(airport-slas.md)] --> loader

    subgraph startup[Startup - fail fast on invalid data]
        loader["loader<br/>TurnDataParser, TurnDataLoader<br/>parse, dedupe identical eventIds,<br/>reject conflicting duplicates"]
        validator["TurnLifecycleValidator<br/>complete, ordered lifecycle<br/>per turn"]
        loader --> validator
    end

    validator --> data["LoadedTurnData<br/>airport SLAs + events<br/>in memory, immutable"]

    subgraph request[Per request]
        recon["turn reconstruction - planned<br/>group by flight + airport +<br/>local arrival date"]
        calc["calculation service - planned<br/>turn and operation durations,<br/>averages, SLA compliance,<br/>daily performance, 1dp HALF_UP"]
        controller["api layer<br/>controllers + date validation<br/>ProblemDetail errors - planned"]
    end

    data --> recon --> calc --> controller
    controller -- "JSON" --> react[React client]
    react -- "GET /api/airports/...<br/>from, to" --> controller
```

## Request sequence: airport performance

```mermaid
sequenceDiagram
    participant UI as React client
    participant API as Controller
    participant SVC as Calculation service
    participant DATA as LoadedTurnData

    UI->>API: GET /api/airports/LGW/performance?from=&to=
    API->>API: validate dates (400 if missing, malformed or reversed)
    API->>SVC: performance(LGW, from, to)
    SVC->>DATA: SLA and events for LGW (404 if unknown airport)
    SVC->>SVC: reconstruct turns, filter by arrival date, aggregate
    SVC-->>API: summary, daily performance, turns
    API-->>UI: 200 JSON (empty collections if no turns)
```

## Assumptions captured

- Source files are read-only and loaded once; no database, queue or cache.
- Invalid or incomplete source data fails startup rather than being omitted.
- A turn's reporting date is the local date of its completed arrival.
- Timestamps are airport-local with no timezone conversion.
- SLA comparison uses unrounded durations; exposed decimals use one decimal place.
