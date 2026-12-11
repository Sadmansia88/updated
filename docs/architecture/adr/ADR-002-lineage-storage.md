# ADR-002: Lineage in PostgreSQL with recursive queries, not Neo4j

Status: accepted, **performance claim not yet measured**

## Context
FR3 needs backward and forward traversal (carton to fabric lot and back), QA1 needs under 2 s over about 200,000 lots and 2,000,000 events with 6 process levels.

## Decision
Store lineage as an edge table `lot_edge(child, parent, quantity, mass, pieces)` with indexes on both ends and traverse with a recursive CTE (`WITH RECURSIVE`, bounded depth 12, minimum depth per lot).

## Why
- The graph is a shallow DAG (6 levels), traversed from a known root: the access pattern recursive CTEs handle well; each level is an index lookup.
- The rest of the data (events, evidence, passports, parties) is relational and needs transactions with the lineage; one store keeps one consistency model.
- Operations: one database to run, back up and secure instead of two.

## Alternatives
Spring Data Neo4j: natural for variable-depth path queries and path visualisation; costs a second store, no shared transaction with events/passports, and a second authorisation model for brand scoping.

## Evidence
`TraceBenchmarkTest` (`mvn test -Pbench`) generates ~200k lots, ~200k edges and 2M events and times backward and forward traces. **It was written but not run by the author** (no Maven access in the build environment), and Neo4j was **not benchmarked at all**. The decision rests on the access pattern argument above until someone runs the benchmark on PostgreSQL (not only on the H2 default) and records the numbers here. If the measured trace exceeds 2 s, the first remedies are the covering index on `lot_edge(child_lot_id, parent_lot_id)` and a materialised closure table; Neo4j is the fallback.
