# Local Development

## Requirements

- Java 25
- PostgreSQL for running the application or the opt-in PostgreSQL integration tests
- The H2 test profile is included for the normal backend test suite

## Configure PostgreSQL

Create a local `fleetflow` database for the application. Set credentials and a
JWT signing secret in the current PowerShell session; keep real values out of
source control:

```powershell
$env:DB_USERNAME = "your_database_user"
$env:DB_PASSWORD = "your_database_password"
$env:FLEETFLOW_JWT_SECRET = "a-random-secret-with-at-least-32-bytes"
```

The default profile connects to `jdbc:postgresql://localhost:5432/fleetflow`.
Flyway applies PostgreSQL migrations at startup, and Hibernate validates the
resulting schema. Back up the database before applying a migration in any
environment containing important data.

Configure SMTP for invitations with `SMTP_HOST`, `SMTP_PORT`,
`SMTP_USERNAME`, and `SMTP_PASSWORD`. Set `FLEETFLOW_PUBLIC_API_URL` to the
public API origin used in invitation emails. The defaults are for local
development only.

To bootstrap the optional platform administrator, set both
`FLEETFLOW_SUPER_ADMIN_EMAIL` and `FLEETFLOW_SUPER_ADMIN_PASSWORD`. The password
must be 12–72 characters. Bootstrap is skipped when both values are unset.

## Run the backend

From `backend`:

```powershell
.\mvnw.cmd spring-boot:run
```

The application listens on port 8080 by default. The health endpoint is
`GET /actuator/health`.

## Run tests

From `backend`, the standard test command uses H2 and does not require Docker or
PostgreSQL:

```powershell
.\mvnw.cmd test
```

The PostgreSQL integration suite is opt-in. Create the separate
`fleetflow_test` database, configure `DB_USERNAME` and `DB_PASSWORD`, then run:

```powershell
.\mvnw.cmd -Dfleetflow.postgres.integration=true test
```

The integration profile connects only to
`jdbc:postgresql://localhost:5432/fleetflow_test`; it does not target the
application database. Flyway manages the schema in that test database. Do not
point `fleetflow_test` configuration at a database containing production or
otherwise valuable data.

## React development proxy

When the React application is run locally on a separate port, proxy API and
credential paths through the same origin used by the browser. A Vite-style
configuration can forward `/api` and `/actuator` to `http://localhost:8080`
while preserving cookies. Do not configure wildcard credentialed CORS:
same-origin proxying keeps the HttpOnly session and CSRF cookies predictable.
