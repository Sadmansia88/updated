# ADR-008: In-memory H2 (PostgreSQL mode) as the default database

Status: accepted, with a known gap

## Why
`mvn spring-boot:run` and `mvn test` work with no installation. A `postgres` profile and `docker-compose.yml` target PostgreSQL.

## Consequences / risk
H2's PostgreSQL mode is not PostgreSQL. SQL was kept to the common subset (recursive CTE, `LIMIT`, `BIGINT` epoch milliseconds, TEXT for JSON), but the PostgreSQL profile was **not run** by the author. First thing to do on a machine with Docker: `docker compose up -d` and `mvn test -Dspring.profiles.active=postgres`-style run, and record any dialect fix here.
