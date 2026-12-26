# Portfolio Backend V2

Spring Boot / Java 21 / Maven backend for Weslie Studio and WesMind.
The Maven project lives in `portfolio/`. Phase 2.3 establishes PostgreSQL connection pooling and Flyway migration tracking.
Phase 2.6 adds the initial domain models and schema; API implementation follows in later phases.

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

## Layered architecture (Phase 2.5)

Inspired by Infyro Farm Connect. Use top-level packages by responsibility;
introduce feature-specific subpackages only as the code grows.

```text
com.weslie.portfolio
├── api
├── config
├── controller
├── dto
│   └── api
├── enums
├── exception
├── mapper
├── model
├── repository
├── security
├── service
├── strategy
├── validation
└── PortfolioApplication.java
```

Models are independent JPA classes with Long identity IDs, Lombok where useful,
and Hibernate CreationTimestamp/UpdateTimestamp on Instant audit fields.
Do not create base or versioned entity superclasses. Use Flyway BIGINT identity
columns and UTC timestamps in future migrations. Add an explicit Version field
only where concurrency requirements justify it.

Use request records with Jakarta validation, explicit mappers, concrete services
with transactional boundaries, and Spring Data repositories named ProjectRepo
and similar. Controllers own HTTP status and service methods return business
results. Use concise names such as create, update, getById and getAll.
Introduce strategy/factory patterns only where interchangeable implementations
are required. Package-info files document the intended layout; no placeholder
controllers, services or domain models are introduced by this restructuring.

Existing API error and success contracts remain unchanged; shared response DTOs
live in dto/api and exception handling in exception. RequestIdFilter remains in
config. Existing business phases and publication/RAG requirements remain intact;
future schema definitions will use Long IDs consistently.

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
needs sufficient schema privileges. V2__create_portfolio_schema.sql introduces the initial domain tables in Phase 2.6.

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
up to date. V2 should also appear as a successful migration and the domain tables should exist.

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

## API endpoint paths (Phase 2.5.3)

Use api/APIConstants.java for versioned base paths. Public endpoints use
/api/v1 and administrative endpoints use /api/v1/admin. PUBLIC_PROJECT and
PUBLIC_MEDIA distinguish public reads from the PROJECT and MEDIA admin paths.
Keep short method-level paths such as /{id}, /login and /publish in controller
annotations. Constants declare paths only; controllers and authorization are
implemented in their respective phases. Public endpoints must expose only
published content.

## URL validation (Phase 2.5.4)

Use validation/ValidUrl on external URL fields in request DTOs. The validator
accepts syntactically valid HTTPS URIs with a host and no embedded user
credentials. Null is allowed for optional URLs; empty strings are invalid.
Combine with @NotBlank for required URLs and use @Size when a length limit is
needed. The existing validation error handler returns field-level errors for
invalid DTOs. No HTTP requests or DNS lookups are performed by the validator.
This is syntax validation, not a destination allowlist or SSRF protection;
future server-side fetching requires separate network security checks.

### URL validation tests (Phase 2.5.5)

UrlValidatorTest covers five valid URLs, nine invalid URLs, null values,
record DTO validation, the default constraint message and field path, and
composition with @NotBlank for required URLs. The Jakarta validator factory
is closed after the tests. Neither Spring Boot startup nor PostgreSQL is needed.

From portfolio/:

```powershell
.\mvnw.cmd "-Dtest=UrlValidatorTest" test
.\mvnw.cmd "-Dtest=UrlValidatorTest,GlobalExceptionHandlerTest" test
```
