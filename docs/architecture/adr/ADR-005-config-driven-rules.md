# ADR-005: Process steps, certificate types and emission factors are configuration; passport sections are beans

Status: accepted

## Decision
`application.yml` (`threadtrace.steps`, `.evidence-types`, `.emission-factors`) defines steps with their allowed loss and BLOCK/FLAG mode, certificate types with the claim they support, and factors. Passport content comes from `PassportContributor` beans ordered with `@Order`.

## Why
QA5: a new step, certificate type or factor needs no code change; a new passport field needs one new class and no edit to lineage, mass-balance or other contributors. `AdaptabilityTest` demonstrates both with property overrides and a test bean.

## Consequences
Behaviour changes by editing YAML, so configuration needs review like code. Unknown step names are rejected at runtime with `UNKNOWN_STEP`.
