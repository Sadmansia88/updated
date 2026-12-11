# Requirement to code to test

| Req | Code | Test |
|---|---|---|
| FR1 registry | `registry/*` | `DemoDataService` seeds through `RegistryService` |
| FR2 events | `lot/application/LotEventService`, `LotController` | `DemoScenarioTest` (seed), `ImportTest` |
| FR3 trace | `TraceService`, `LineageRepository` (recursive CTE), `LineageBuilder` | `DemoScenarioTest.backwardAndForwardTraceReachTheOtherEnd`, `TraceBenchmarkTest` |
| FR4 mass balance | `massbalance/MassBalancePolicy`, step config | `MassBalancePolicyTest`, `DemoScenarioTest.blockedStepIsRefusedWith422...` |
| FR5 evidence | `evidence/*`, `ExpiryScanner` | `DemoScenarioTest.expiringCertificates...`, `...newCertificateCreatesANewPassportVersion...` |
| FR6 footprint | `footprint/*`, `FootprintVisitor` | `AllocationStrategyTest`, passport footprint section |
| FR7 passport | `passport/*`, `PublicPassportController`, `QrService` | `DemoScenarioTest` (QR, ETag, versions) |
| FR8 audiences | `AudienceProjector`, `AudienceRestrictedPassportAccess`, `SecurityConfig` | `...publicSurfaceContainsNoConfidentialValue`, `...brandSeesItsOwnPassport...`, `...crossBrandLotAndTraceAccessIsRefused` |
| FR9 import | `importer/*` (Spring Batch, Adapter) | `ImportTest` |
| FR10 integrity | `integrity/*`, `/api/public/verify/{key}` | `...tamperingWithAnEventIsDetected...` |
| QA1 | ADR-002 | `TraceBenchmarkTest` (on demand, unrun) |
| QA2 | `ProblemScanner`, `ClaimEvaluator`, `DemoDataService` | `...everyPlantedProblemIsDetected`, `...passportsOnlyShowSupportedClaims` |
| QA3 | ADR-004 | `...publicSurfaceContainsNoConfidentialValue`, `ArchitectureFitnessTest` |
| QA4 | ADR-006 | `...publicPassportIsServedFromCacheWhenTheDatabaseIsDown`, `...conditionalRequestsAnswer304` |
| QA5 | ADR-005 | `AdaptabilityTest` |
