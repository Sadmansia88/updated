# Utility tree, scenarios and trade-off analysis (ATAM-style)

Priority = (business importance, architectural difficulty), H/M/L.

```
Utility
├── Performance
│   └── QA1  Backward/forward trace over 6 levels, 200k lots / 2M events < 2 s        (H,H)
│   └── QA4  Public passport page < 2 s on throttled mobile                             (H,M)
├── Correctness
│   └── QA2  Planted problems all detected; no unsupported claim published             (H,M)
│   └── FR10 Altered events are detected                                                (M,M)
├── Security / Confidentiality
│   └── QA3  No confidential field public; cross-brand access refused                   (H,M)
├── Availability
│   └── QA4  Public passport served from cache when the DB is down                      (H,L)
└── Modifiability
    └── QA5  New certificate type / step / factor by config; new field without editing core (M,L)
```

## Approaches mapped to scenarios
| Scenario | Approach | Sensitivity point | Trade-off | Risk |
|---|---|---|---|---|
| QA1 | recursive CTE on `lot_edge`, bounded depth, indexes | index on both edge columns | single store simplicity vs graph-native speed | **Not measured yet** (R1) |
| QA2 | supported claim = min(declared, certified), mass-weighted mix; scanner re-evaluates all | claim math in `ClaimEvaluator` | strictness may under-state a valid claim until evidence is attached | none known |
| QA3 | field-level visibility + one projector + three DTOs + proxy | `AudienceProjector` | extra DTO types vs fail-closed design | a contributor given the wrong visibility leaks; mitigated by scan test (R2) |
| QA4 | memory + disk cache of public views, ETag | cache warm-up | stale view during outage vs availability | never-published passport unavailable in outage |
| QA5 | YAML rules + contributor beans | `TtProperties` binding | flexibility vs runtime-only validation of config | typo in a step name found at runtime |
| FR10 | per-lot hash chain + cross-lot parent heads | canonical field order in `HashChain` | tamper evidence vs no external anchor | DB admin rewriting whole chains (R3) |

## Trade-offs
- **Consistency vs availability (QA2 vs QA4):** passports are generated synchronously in the event transaction (consistent), while the public cache is eventually fresh (after commit). Accepted: stale reads are acceptable only during an outage.
- **Confidentiality vs traceability (QA3 vs FR3):** a brand needs the full chain for its own lots but a public viewer only countries. Resolved by audience-specific projections of one stored passport, at the cost of three DTOs.
- **Simplicity vs performance (ADR-002):** one database now, a closure table or graph store later if R1 materialises.

## Risks and non-risks
R1 QA1 unmeasured. R2 visibility mistakes in future contributors. R3 hash chain has no external anchor. R4 PostgreSQL profile untested. Non-risk: layering (enforced by tests).
