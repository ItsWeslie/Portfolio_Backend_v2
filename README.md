# Portfolio Backend V2

Spring Boot / Java 21 / Maven backend for Weslie Studio and WesMind.
The Maven project lives in `portfolio/`. Phase 2.3 establishes PostgreSQL connection pooling and Flyway migration tracking.
Business tables and API implementation follow in later phases.

## Local configuration (PowerShell)

Use your own local PostgreSQL credentials. Do not commit them.

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/portfolio"
$env:DB_USERNAME="your-local-username"
$env:DB_PASSWORD="your-local-password"
cd portfolio
.\mvnw.cmd spring-boot:run
```

Set the same variables in IntelliJ's Run Configuration when starting the app there.
`PORT` defaults to 8080. The database must already exist and be reachable; the
application does not create the database. `application-local.properties` may be
used for ignored overrides with the `local` Spring profile. Never store secrets
in the tracked `application.properties`.

## Module boundaries

Content: profile, project, technology, education, certification, experience, resume.
Platform: auth, media, publication, common. Intelligence: knowledge and wesmind.
Package documentation records the intended responsibilities. Implementation follows
in later phases; do not introduce empty service/controller classes.

## Validation

The generated context-load test requires a configured PostgreSQL database and
may apply migrations during startup. Run tests against a dedicated test database,
not the live/production database. Testcontainers remains deferred until Phase 2.7.

## Amazon RDS development database

Keep your existing DB_URL, DB_USERNAME and DB_PASSWORD in IntelliJ's local
Run Configuration or the process environment. No AWS hostname, credentials or CA
bundle are committed. For RDS, prefer a JDBC URL such as
`jdbc:postgresql://YOUR_RDS_ENDPOINT:5432/portfolio?sslmode=verify-full&sslrootcert=C:/certs/global-bundle.pem`
using the official AWS RDS CA bundle. Restrict access to your IP in the demo
security group; use private networking and least-privilege accounts for production.
Start a stopped RDS instance before starting the application.

HikariCP defaults to at most five connections and one minimum idle connection
per application instance. Override DB_POOL_MAX and DB_POOL_MIN as needed
(0 <= min <= max); DB_POOL_CONNECTION_TIMEOUT is milliseconds. The pool timeout
is for borrowing a connection, not a query execution deadline. Account for all
application replicas when sizing the database connection limit.

## Flyway

Migration files live in `portfolio/src/main/resources/db/migration/`.
V1__initialize_database.sql deliberately executes only SELECT 1, establishing
versioned migration history without creating premature business tables.
Flyway creates its schema history table automatically and runs pending migrations
at application startup before Hibernate validates the mapped schema.

Do not edit a migration after it has been applied. Add V2, V3, etc. for changes.
Clean and automatic baselining are disabled. If Flyway detects a non-empty schema
without migration history, inspect the database and plan an explicit baseline
rather than turning on automatic baseline or deleting data. The migration account
needs sufficient schema privileges. Business tables arrive in Phase 2.6.

### Local verification

From the repository root, switch to feature/backend-foundation and pull it.
Start the app from portfolio/ using the existing environment settings.
Check http://localhost:8080/actuator/health for status UP and inspect startup logs
for successful Flyway migration. In the configured database schema, query:

```sql
SELECT version, description, success
FROM flyway_schema_history
WHERE version = '1';
```

Expect one successful V1 entry. Restart and confirm Flyway reports the schema is
up to date. No domain tables are expected in this phase.

## API response and error conventions (Phase 2.4)

Use ApiResponse.of(message, data) for successful JSON endpoints that need an
envelope. Return the correct HTTP status using ResponseEntity (201 for creates,
204 without a body for deletions). Public aggregate reads, downloads, Actuator
and the existing WesMind {reply} contract need not use a success envelope.

Throw ApiException with ErrorCode.NOT_FOUND, BAD_REQUEST or CONFLICT for expected
business failures. Messages must be safe for public display. GlobalExceptionHandler
normalizes MVC failures, body/parameter validation, malformed JSON, optimistic
locking conflicts and unexpected exceptions. It preserves standard HTTP headers
and returns the following shape:

```json
{
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed",
  "fieldErrors": [{"field": "title", "message": "Title is required"}],
  "requestId": "00000000-0000-0000-0000-000000000000"
}
```

RequestIdFilter generates an identifier per request and sends X-Request-Id.
Server-side 5xx logs include the ID and exception type without raw request values.
Validation constraint messages must not interpolate confidential input. Errors
before MVC dispatch (including future security filters) may use the framework's
safe fallback; align authentication failures in Phase 3. Do not wrap responses
automatically or return HTTP 200 for errors.

Targeted MockMvc tests do not need PostgreSQL or Testcontainers. From portfolio/:
```powershell
.\mvnw.cmd "-Dtest=GlobalExceptionHandlerTest" test
```

These tests use test-only fixture routes; no demo API endpoints are deployed.
The generated full application context test still requires a dedicated test DB.
