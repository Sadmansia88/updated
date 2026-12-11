# Domain model (DDD)

## Ubiquitous language
| Term | Meaning |
|---|---|
| Lot | A traceable quantity of material at one stage (fabric, cut bundle, garments, carton). Has a unit (KG, PIECE, CARTON). |
| Event | An immutable, hash-chained fact about a lot: receive, cut, sew, ..., ship, correct. |
| Edge | "This child lot was made from that parent lot": quantity, mass and pieces taken. |
| Mass balance | Output mass must not exceed input mass nor fall below input minus the step's allowed loss. |
| BLOCK / FLAG | What a violated rule does: reject the event, or record it with a flag. |
| Evidence | A certificate or test report with type, issuer, scope (supplier or lot) and validity dates. |
| Declared vs supported claim | What the supplier says vs `min(declared, certified)` for a valid certificate. Only supported claims are published. |
| Passport | The versioned, per-style, per-shipment product record. A new version appears only when content changes. |
| Audience | PUBLIC, BRAND or AUDITOR. Every passport field has the lowest audience that may see it. |
| Finding | A problem the scanner detected (over-claim, expired certificate, mass-balance violation, orphan lot, failed test). |

## Bounded contexts and relationships
```mermaid
flowchart LR
    Registry[Registry<br/>master data] -->|upstream| Lot
    Lot[Lot and lineage<br/>core] -->|events| Footprint
    Lot -->|events| Passport
    Evidence[Evidence] -->|events| Passport
    Evidence -->|certified %| Claims
    Claims -->|supported claims| Passport
    Footprint -->|per-piece| Passport
    Integrity -->|hash proof| Passport
    Audit -->|findings| Passport
    Importer -->|commands| Lot
```
Lot, Evidence and Passport are the core. Registry is a supporting context (customer/supplier: Lot conforms to it). Importer is an anti-corruption layer: factory file formats stop at `RowTranslator`, which produces the same `RecordEvent` command as the API.

## Aggregates
- **Lot** (root) with its event stream: invariants are mass balance, no over-consumption, hash chain continuity. State transitions are guarded by `LotState`.
- **Passport** (immutable per version): invariant is that no confidential field leaves through the PUBLIC projection.
- **Evidence**: validity interval and scope.
