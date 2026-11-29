# Running the supplied frontend against this backend

Requires Node.js 22+ and Java 25. The frontend is the supplied application and is
not modified.

```bash
# 1. backend (http://localhost:8080)
./gradlew bootRun

# 2. frontend, in another terminal
cd frontend
npm ci
printf 'VITE_USE_MOCK_API=false\nVITE_API_BASE_URL=http://localhost:8080\n' > .env.local
npm run dev        # http://localhost:5173
```

`frontend/.env.local` is git-ignored and must not be committed. If port 8080 is
taken, start the backend with `SERVER_PORT=8081 ./gradlew bootRun` and point
`VITE_API_BASE_URL` at it. The backend allows the `http://localhost:5173` origin by
default; use `APP_CORS_ALLOWED_ORIGINS` for another frontend origin.

## Frontend checks

```bash
cd frontend
rm -f .env.local   # see below
npm test && npm run lint && npm run build
```

The supplied unit tests read Vite's environment, and 4 to 7 of them fail when a
`.env.local` that disables demo mode exists (they assume the defaults). Run the
checks without `.env.local`, or with `VITE_USE_MOCK_API=true`, which still leaves
4 failures in `config.test.ts` that expect no base URL. This is a property of the
supplied tests, not of the backend, and the frontend was left unchanged.

## Verified

With the backend and `npm run dev` running, a headless Chrome walk-through of the
dashboard showed:

- Network summary: 85.7% SLA compliance, 140 turns, 35.0 min average; strongest
  AMS (100.0%), needs attention LTN (46.4%).
- All five airports open their detail view with the right SLA target, daily bars
  and turn cards.
- Changing the date range updates the data: one day (3 August) gives 20 turns and
  85.0%; a range with no turns shows "No turns were found in this date range".
- 21 API calls, none failed; CORS accepted. The only console message was a 404 for
  `/favicon.ico`, which the supplied frontend does not provide.
- Frontend `npm test` (61 tests), `npm run lint` and `npm run build` pass.
