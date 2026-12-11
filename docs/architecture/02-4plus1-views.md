# 4+1 views

## Logical view
Bounded contexts as modules: **registry** (brands, parties, styles, shipments), **lot** (events, lineage, state), **massbalance**, **evidence**, **claims**, **footprint**, **integrity**, **audit**, **passport**, **importer**, **security**.
Key design patterns, each where the brief names it:

| Pattern | Where |
|---|---|
| Composite | `LineageComponent` = `SourceLot` or `DerivedLot` (lot lineage tree) |
| Visitor | `ContentVisitor` (claims roll-up), `FootprintVisitor` over the composite |
| Strategy | `AllocationStrategy` = `ByMassAllocation` or `ByPieceCountAllocation`, chosen by configuration |
| Builder | `PassportBuilder`, `PassportSection.Builder` |
| Adapter | `RowSource` implemented by `CsvRowSource`, `XlsxRowSource` |
| Proxy | `AudienceRestrictedPassportAccess` in front of `DefaultPassportAccess` |
| State | `LotStatus`, `LotState`, `LotStates` (ACTIVE, CONSUMED, SHIPPED, QUARANTINED) |
| Observer | Spring application events: `LotEventRecorded`, `ProcessDataCaptured`, `EvidenceChanged`, `CertificateExpiring`, `CertificateExpired`, `PassportPublished` |

## Process view
```mermaid
sequenceDiagram
    participant F as Factory
    participant L as LotEventService
    participant D as DB
    participant P as PassportRefreshListener
    participant S as PassportService
    participant C as PublicPassportCache
    F->>L: POST /api/events (ship)
    L->>D: append hash-chained event, update projection
    L-->>P: LotEventRecorded(shipmentRef)
    P->>S: generateForShipment
    S->>D: insert passport version (only if content changed)
    S-->>C: PassportPublished (after commit)
```
Expiry: the daily `ExpiryScanner` publishes `CertificateExpiring` (alert) and `CertificateExpired`; `PassportRefreshListener` recalculates every downstream passport, producing a new version when the supported claim changes.

## Development view
Maven single module, packages by module (`com.threadtrace.<module>.{domain,application,infra}`). Tests: unit (mass balance, allocation), architecture fitness (ArchUnit), scenario tests on the seeded dataset, import tests, an on-demand benchmark.

## Physical view
One JVM, one database. Default: in-memory H2 in PostgreSQL mode (zero setup). `postgres` profile + `docker-compose.yml` for PostgreSQL. Evidence files on local disk behind the `EvidenceStorage` port (MinIO would be another adapter). The public cache directory (`data/public-cache`) lets a restarted instance still serve passports while the database is down.

## Scenarios (+1)
1. Consumer scans a QR code: `/p/{key}` -> `PublicPassportService` -> DB, or cache on `DataAccessException`.
2. Auditor asks "which lots are suspicious": `/api/audit/findings` -> `ProblemScanner`.
3. Factory posts a sew event losing 8%: `MassBalancePolicy` -> BLOCK -> HTTP 422, nothing stored.
4. A certificate expires: scanner -> event -> passport v2 without the claim.
