# C4 model

## Level 1: system context

```mermaid
flowchart LR
    consumer([Consumer<br/>scans QR code])
    brand([Brand user<br/>NORDIC, BERLINE])
    factory([Factory operator])
    auditor([Auditor])
    tt[[ThreadTrace<br/>traceability and passports]]
    erp[(Factory systems<br/>CSV / XLSX exports)]
    consumer -- "public passport page" --> tt
    brand -- "own passports, traces" --> tt
    factory -- "events, evidence, imports" --> tt
    auditor -- "all views, findings" --> tt
    erp -- "daily exports" --> factory
```

Out of scope (from the brief): certification bodies, EU registry, RFID/NFC, blockchain, replacing the ERP.

## Level 2: containers

```mermaid
flowchart TB
    subgraph app[ThreadTrace: one Spring Boot process]
        web[Spring MVC + Thymeleaf<br/>REST controllers, public pages]
        sec[Spring Security<br/>HTTP Basic, roles, per-brand scope]
        mods[Domain modules<br/>see level 3]
        batch[Spring Batch<br/>import job]
        sched[Scheduler<br/>daily expiry scan]
        cache[Public passport cache<br/>memory + disk]
    end
    db[(PostgreSQL / H2<br/>events, lineage, passports)]
    disk[(Evidence files<br/>local disk behind a port)]
    web --> sec --> mods
    batch --> mods
    sched --> mods
    mods --> db
    mods --> disk
    mods -- "publishes public view" --> cache
    web -- "fallback when DB fails" --> cache
```

## Level 3: components (modules, hexagonal inside each)

```mermaid
flowchart LR
    registry --> shared
    lot --> registry
    lot --> massbalance
    evidence --> lot
    claims --> evidence
    claims --> lot
    footprint --> lot
    integrity --> lot
    audit --> claims
    audit --> evidence
    importer --> lot
    passport --> audit
    passport --> claims
    passport --> footprint
    passport --> integrity
    passport --> evidence
    passport --> lot
```

The `demo` loader uses lot, evidence and registry. The enforced rules are in `ArchitectureFitnessTest`.

Each module has `domain` (plain Java), `application` (use cases, ports), `infra.jdbc` / `infra.web` / `infra.storage` (adapters).
Dependencies point inwards and between modules form a DAG, both enforced by ArchUnit.
