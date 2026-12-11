# Fitness functions

Automated checks that keep the architecture honest (lesson 21-22). All run with `mvn test`, except the benchmark.

| # | Characteristic | Check | Where |
|---|---|---|---|
| F1 | Hexagonal core | `..domain..` has no Spring, Jakarta, infra or application dependency | `ArchitectureFitnessTest` |
| F2 | Layering | `..application..` does not depend on `..infra.web..` | same |
| F3 | Layering | controllers do not depend on `..infra.jdbc..` | same |
| F4 | Testability | no `@Autowired` anywhere (constructor injection) | same |
| F5 | Confidentiality (QA3) | `PublicPassportView` has no dependency on the Brand or Auditor view types | same |
| F6 | Extensibility (QA5) | `lot..` does not depend on footprint, passport, claims, audit, importer | same |
| F7 | Modularity | module slices are free of cycles | same |
| F8 | Confidentiality (QA3) | no confidential value appears in any public endpoint or page | `DemoScenarioTest.publicSurfaceContainsNoConfidentialValue` |
| F9 | Claim correctness (QA2) | every planted problem is detected, passports show only supported claims | `DemoScenarioTest` |
| F10 | Availability (QA4) | public passport served from cache with the DB table removed | `DemoScenarioTest.publicPassportIsServedFromCacheWhenTheDatabaseIsDown` |
| F11 | Integrity (FR10) | altering a stored event is detected | `DemoScenarioTest.tamperingWith...` |
| F12 | Adaptability (QA5) | new step, certificate type, emission factor by configuration; new field by one bean | `AdaptabilityTest` |
| F13 | Performance (QA1) | traces on ~200k lots / 2M events under 2 s | `TraceBenchmarkTest` (`mvn test -Pbench`) |

F13 has not been executed by the author of this document (no build environment available). Treat QA1 as unproven until it has been run.
