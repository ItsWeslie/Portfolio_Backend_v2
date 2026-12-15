# Portfolio Backend V2

Spring Boot / Java 21 / Maven backend for Weslie Studio and WesMind.
The Maven project lives in `portfolio/`. Phase 2.2 establishes configuration
and module boundaries; no database migration or API implementation is included yet.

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

The generated context-load test requires a configured PostgreSQL database.
Testcontainers remains deferred until Phase 2.7. Phase 2.3 will establish the
Flyway migration and database integration. No framework version changes in 2.2.
