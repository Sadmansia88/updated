# ADR-003: Immutable hash-chained events with projections (CQRS-lite)

Status: accepted

## Decision
`lot_event` is append-only. Each event stores `prev_hash` and `hash = SHA-256(prev | lot | seq | type | time | qty | unit | inputs | payload)`. The `lot` table (remaining quantity, status) is a projection. Events of a derived lot embed the head hashes of its parents in `inputs`, so chains are linked across lots. Passports are a stored read model with their own versions.

## Why
FR10 needs tamper evidence; FR2/FR4 need an auditable history; corrections must not rewrite history, so a `correct` event compensates.

## Consequences
+ `IntegrityService.verifyLot` recomputes the chain; `PassportService.verify` proves a passport's recorded heads still sit on the lots' chains.
- Not full event sourcing: the projection is updated in the same transaction instead of being rebuilt from the stream. A database administrator who rewrites every hash from a point onward cannot be detected by the chain alone; the passport's published `integrityRoot` is the external anchor (blockchain is out of scope).
