# ADR-001: Modular monolith with hexagonal layering per module

Status: accepted

## Context
Brief: one Spring Boot product, one team, course material on layered/hexagonal/clean architecture and on service-based and modular-monolith styles. Quality attributes pull in different directions: traces need joins across lots and events (QA1), passports need consistent claims (QA2), delivery needs to survive a database outage (QA4).

## Decision
One deployable. Inside it, one package tree per bounded context with `domain` / `application` / `infra` and a one-way dependency rule, enforced by ArchUnit (see fitness-functions.md).

## Alternatives
- Microservices / service-based: separate `passport` and `lot` services would give independent scaling, but every passport needs a consistent read of lineage, claims and evidence; distributed transactions or eventual consistency would make "no passport publishes an unsupported claim" harder to guarantee. Team size does not justify it.
- Plain layered (controller/service/repository for the whole app): simplest, but modules would leak into each other and QA5 (add a field without touching lineage code) would degrade over time.

## Consequences
+ One transaction covers event, projection and passport refresh. + Modules can be extracted later because dependencies form a DAG.
- A single process is a single failure domain: that is why the public passport has a cache (ADR-006).
