# ADR-007: Spring `JdbcClient` instead of JPA

Status: accepted

## Why
Recursive CTEs, append-only events and read models are SQL-shaped; JPA's entity lifecycle and dirty checking add nothing for immutable rows and would hide the queries that matter for QA1. Each repository is a small adapter in `infra.jdbc`, easy to replace.

## Consequences
More hand-written SQL; schema is plain `schema.sql` with `CREATE TABLE IF NOT EXISTS` (no migrations tool; Flyway would be the next step for a real deployment).
