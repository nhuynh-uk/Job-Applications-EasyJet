# Configuration

Every setting has a local default, so nothing needs configuring to run the exercise. No AWS account
or credentials are needed ([deployment notes](AWS_CONFIGURATION.md)).

A setting can be overridden in three ways, which all work on macOS, Linux and Windows:
- an environment variable (in the table below);
- `--args` on `bootRun`, for example `./gradlew bootRun --args="--server.port=8081"`;
- a command-line argument to the jar, for example `java -jar app.jar --server.port=8081`.

| Setting | Property | Environment variable | Default |
|---|---|---|---|
| Events file | `app.data.events-path` | `APP_DATA_EVENTS_PATH` | `data/turn-events.json` (relative to the working directory) |
| SLA file | `app.data.slas-path` | `APP_DATA_SLAS_PATH` | `data/airport-slas.md` |
| Allowed CORS origins (comma-separated) | `app.cors.allowed-origins` | `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` |
| Port | `server.port` | `SERVER_PORT` | `8080` |
| Longest date range per request (days) | `app.api.max-range-days` | `APP_API_MAX_RANGE_DAYS` | `366` |
| Accepted `X-API-Key` values (comma-separated; empty disables the check) | `app.security.api-keys` | `APP_SECURITY_API_KEYS` | empty |
| Per-client rate limit on `/api/**` (requests/minute) | `app.rate-limit.requests-per-minute` | `APP_RATE_LIMIT_REQUESTS_PER_MINUTE` | `300` |
| Rate limiting on or off | `app.rate-limit.enabled` | `APP_RATE_LIMIT_ENABLED` | `true` |
| Airport time zones | `app.airports.time-zones[CODE]` | (set in `application.properties`) | London for LGW, LTN, MAN, BRS; Amsterdam for AMS |

## Behind a proxy

The rate limit keys on the client address. Behind a trusted proxy, set
`server.forward-headers-strategy=native` so that is the real client address. Don't set it without a
proxy, because clients could then forge their address. The limiter remembers at most
`app.rate-limit.max-tracked-clients` addresses (10,000 by default). Beyond that, new addresses share
a single allowance, so a flood of distinct addresses is throttled together and cannot evict or slow
the clients already tracked.

## Observability

- Every response carries an `X-Request-Id`, which also appears in the logs and in error bodies.
- `/actuator/health` is open for probes.
- `/actuator/metrics` exposes request metrics and data-quality gauges (`turnperformance.*`). When API
  keys are set, everything under the actuator base path (`/actuator`, or whatever
  `management.endpoints.web.base-path` says) except health needs the same `X-API-Key` as the API.
  Even so, in a deployment, serve actuator on an internal port with `management.server.port`; the key
  check does not apply on a separate management port, which should simply not be reachable publicly.
