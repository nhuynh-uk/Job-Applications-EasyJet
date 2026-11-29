# Testing Strategy

The solution should be tested at multiple levels. Unit tests prove the domain
rules, API tests prove the backend contract, and the supplied React application
proves that the complete system works as expected.

## 1. Unit tests

Cover isolated domain and data-processing logic:

- Event parsing and validation.
- Duplicate event handling.
- Airport SLA Markdown parsing.
- Turn reconstruction from unsorted events.
- Operation duration calculations.
- Total turn duration and SLA comparisons.
- Date-range filtering.
- Average and compliance calculations.
- Rounding and boundary cases.

## 2. Integration and API tests

Run the Spring application with representative test data and verify:

- All three API endpoints.
- Actual HTTP status codes.
- Response JSON structure and values.
- Inclusive date ranges.
- Empty valid ranges.
- Missing or malformed dates.
- Reversed date ranges.
- Unknown airport codes.
- CORS preflight behaviour.

These tests should use the real application wiring rather than only mocked
controllers.

## 3. Contract tests

Compare endpoint responses with the supplied API contract. Confirm field names,
types, nesting and required collections match what the React application expects.
This is particularly important for the detailed airport response containing
turns and operations.

## 4. Postman testing

Create a Postman collection for manual API verification. Use environment
variables such as:

- `baseUrl`
- `from`
- `to`
- `airportCode`

Include requests for:

- SLA definitions.
- Portfolio performance.
- Airport detail performance.
- Valid and empty date ranges.
- Invalid and reversed date ranges.
- Unknown airports.

Postman is useful for exploratory testing, debugging and demonstrating the API,
but it does not replace automated tests.

## 5. React integration testing

Run the supplied React application against the real backend with mock API mode
disabled. Verify:

- The dashboard loads real data.
- Airport comparisons render correctly.
- Airport detail shows turns and operations.
- Date-range changes update the results.
- Loading and API-error states behave correctly.
- The browser console has no unexpected errors.
- Network requests use the expected URLs and response data.

Also run the supplied frontend checks:

```text
npm test
npm run lint
npm run build
```

## 6. End-to-end smoke testing - stretch goal

If time allows, add a small Playwright smoke test. It should cover the highest
value user journey:

1. Start the backend and React application.
2. Open the dashboard.
3. Confirm real performance data is displayed.
4. Select an airport.
5. Confirm detailed turns and operations are visible.
6. Change the date range.
7. Confirm the displayed results update.

This is a stretch goal rather than a core requirement. It should not delay the
unit, API, contract and manual React integration checks.

## Recommended minimum before submission

- Unit tests pass.
- Spring integration and contract tests pass.
- Postman happy-path and negative cases have been checked.
- The real React application works against the backend.
- Frontend tests, lint and build pass.
- Playwright smoke testing is added if time permits.

