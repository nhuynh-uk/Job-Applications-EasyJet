# ADR-007: API input and error rules

**Status:** Accepted

## Context
The frontend treats any non-2xx response as a failure, and the contract asks for conventional
status codes. Good errors must be consistent, useful and free of internal detail.

## Decision
- **Valid input:**
  - `from` and `to` are required `YYYY-MM-DD` dates;
  - `from` must not be after `to`;
  - the range spans at most 366 days;
  - each parameter is given once.

  Anything else is `400`.
- **Airport codes** are case-sensitive, as the contract says of all values. An unknown code,
  including `lgw`, is `404`.
- **Valid range, no turns:** `200` with empty collections.
- **One error shape everywhere:** RFC 9457 problem documents with `title`, `status`, `detail`,
  `instance` and `requestId`. That covers:
  - Spring MVC errors;
  - a replacement `/error` controller;
  - a Tomcat valve for requests the container rejects outright.
- **No internals in errors:** unexpected exceptions are logged in full and returned as a generic 500.
- **Other responses:**
  - `429` with `Retry-After` from the per-client rate limit;
  - `401` only when API keys are configured;
  - `Cache-Control: no-cache` and an `ETag` on success.

## Alternatives rejected
- **Lenient parsing** (first of repeated parameters, case-insensitive codes): it hides client bugs.
- **Spring Boot's default error JSON:** a second, inconsistent shape.

## Consequences
Clients and the frontend get one predictable contract. Tests: `ApiErrorHandlingTest`,
`ApiHardeningIntegrationTest`, `ObservabilityIntegrationTest`, `ContainerErrorResponseTest`.
