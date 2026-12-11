# ADR-004: Audience views by projection, DTO per audience, Proxy at the boundary

Status: accepted

## Decision
Every `PassportField` carries the lowest audience that may see it. `AudienceProjector` is the only place that narrows. It returns one of three DTO types (`PublicPassportView`, `BrandPassportView`, `AuditorPassportView`); the public type has no field that could carry brand or auditor data. `AudienceRestrictedPassportAccess` (Proxy) decides who may read what and answers 404, not 403, for another brand's passport so existence is not revealed.

## Why
QA3 requires zero confidential fields on public endpoints. Filtering at the end of a pipeline ("remove these fields") fails open when a new field is added; here a new field has to be given a visibility to exist, and the public DTO cannot grow by accident.

## Consequences
New contributors must name a visibility for each field (QA5 stays cheap). Tests scan every public URL for planted confidential values.
