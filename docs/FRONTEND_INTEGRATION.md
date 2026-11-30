# Running the supplied frontend against this backend

Requires Node.js 22.12 or newer (the supplied Vite version needs it) and a JDK 17+ to run Gradle,
which fetches Java 25 itself. The frontend is the supplied application and is not modified.

```bash
# 1. backend (http://localhost:8080), from the repository root
./gradlew bootRun                     # Windows: gradlew.bat bootRun

# 2. frontend, in another terminal
cd frontend
npm ci
cp .env.example .env.local            # Windows: copy .env.example .env.local
#    then edit .env.local and set VITE_USE_MOCK_API=false
npm run dev                           # http://localhost:5173
```

`frontend/.env.local` is git-ignored and must not be committed. `.env.example` already points
`VITE_API_BASE_URL` at `http://localhost:8080`.

**Check you're on real data:** Luton shows **46.4%**. Any other figure means demo mode is still on.
Vite reads `.env.local` only at startup, so restart `npm run dev` after editing it.

**If a port is taken** (these work on every platform):
- **Backend:** run `./gradlew bootRun --args="--server.port=8081"`, then set `VITE_API_BASE_URL` to
  match.
- **Vite on 5174:** add `--app.cors.allowed-origins=http://localhost:5174` to the backend's `--args`.

## Frontend checks

Run these with **no** `.env.local` present, so rename or delete it first:

```bash
cd frontend
npm test
npm run lint
npm run build
```

The supplied unit tests assume the default environment. With no `.env.local`, all 61 pass. With a
`.env.local` that disables demo mode, 7 fail: 3 in `config.test.ts`, 3 in `client.test.ts` and 1 in
`Masthead.test.tsx`. Run the checks without `.env.local`. This is a property of the supplied tests,
not of the backend, and the frontend was left unchanged.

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
