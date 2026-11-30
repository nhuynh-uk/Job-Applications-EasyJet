# AWS configuration (deployment only)

The application needs **no AWS account, credentials or SDK to build, test or run
locally**. This note records how it would take configuration from AWS if it were
deployed there. No AWS dependency has been added to the project.

## Local configuration (default)

All settings come from `application.properties` with environment-variable overrides. The full table
is in the [README](../README.md#configuration). The settings a deployment would most likely change:

| Property | Environment variable | Default |
|---|---|---|
| `app.data.events-path` | `APP_DATA_EVENTS_PATH` | `data/turn-events.json` |
| `app.data.slas-path` | `APP_DATA_SLAS_PATH` | `data/airport-slas.md` |
| `app.cors.allowed-origins` | `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5173` (comma-separated list) |
| `app.security.api-keys` | `APP_SECURITY_API_KEYS` | empty (check off) |
| `app.rate-limit.requests-per-minute` | `APP_RATE_LIMIT_REQUESTS_PER_MINUTE` | `300` |
| `server.port` | `SERVER_PORT` | `8080` |

## What would live where in AWS

Nothing in this exercise is secret: the event and SLA files are static inputs and
the settings above are not credentials. If a real deployment grew secrets, the
split would be:

| Kind | AWS service | Example (illustrative names) |
|---|---|---|
| Non-secret settings | Systems Manager Parameter Store | `/turn-performance/prod/app.cors.allowed-origins` |
| Secrets (none today) | Secrets Manager | `turn-performance/prod/<secret-name>` |
| Static input files | S3 or baked into the image | would need a loader change; out of scope |

Parameter names, secret names, region and IAM roles have **not** been chosen.

## How it would be wired

1. Add Spring Cloud AWS (`spring-cloud-aws-starter-parameter-store` and, only if
   needed, `spring-cloud-aws-starter-secrets-manager`) in a deployment-specific build.
2. Enable it with a profile so local runs are untouched, e.g. in
   `application-aws.properties`:

   ```properties
   spring.config.import=aws-parameterstore:/turn-performance/prod/,aws-secretsmanager:turn-performance/prod
   ```

   Do not use the `optional:` prefix in production: a missing parameter set should
   stop startup, consistent with the fail-fast policy in ADR-004.
3. Run with `SPRING_PROFILES_ACTIVE=aws`. Parameter names map to properties
   (`/turn-performance/prod/app.cors.allowed-origins` -> `app.cors.allowed-origins`).
4. Grant the task or instance role least privilege: `ssm:GetParametersByPath` on that
   path and `secretsmanager:GetSecretValue` on those secrets, plus `kms:Decrypt` for
   SecureString values. Use the role's credentials via the default AWS provider chain.
   Never commit access keys or put them in properties.

## Verified locally

- With no AWS environment variables or profile, the application starts and serves
  all three endpoints.
- Overriding every property above through environment variables works
  (see `ConfiguredCorsOriginsTest` for the CORS list).
