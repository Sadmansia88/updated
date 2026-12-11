# ThreadTrace

Garment supply-chain traceability and digital product passports (Spring Boot 3.4, Java 17, Maven).
A modular monolith: lots and hash-chained events, lineage traces, mass balance, certificates and claims,
footprint, audience-restricted passports with QR codes, factory imports, integrity verification.

## Verification status (read this first)

This project was written in an environment where Maven Central was blocked, so **it has not been compiled with
Maven and no test has been run**. What was checked: all 129 Java files parse with `javac` 21 (no syntax errors; only
the missing-library symbol errors that are expected without dependencies), and module dependencies were checked for
cycles with a script. Expect to fix a few compile errors on first build.
Not done: running the tests, the PostgreSQL profile, the 200k-lot benchmark (QA1), the Neo4j comparison (not attempted).

## Run

```
mvn spring-boot:run -Dspring-boot.run.profiles=demo      # in-memory H2, seeded demo data
mvn test                                                 # unit, architecture, scenario, import tests
mvn test -Pbench                                         # QA1 benchmark: ~200k lots, 2M events (needs ~3 GB heap)
docker compose up -d && mvn spring-boot:run -Dspring-boot.run.profiles=postgres,demo   # PostgreSQL
```

Demo users (HTTP Basic, `application.yml`): `factory/factory123`, `auditor/auditor123`, `nordic/nordic123` (brand NORDIC),
`berline/berline123` (brand BERLINE).

## Try it (demo profile)

```
curl localhost:8080/p/SHP-002-NJ-200                                   # public page (open in a browser)
curl localhost:8080/api/public/passports/SHP-002-NJ-200                # public JSON: shows 20% recycled, not the 50% claimed
curl localhost:8080/api/public/verify/SHP-002-NJ-200                   # integrity proof
curl -u auditor:auditor123 localhost:8080/api/audit/findings           # the planted problems
curl -u nordic:nordic123 localhost:8080/api/trace/backward/CTN-ORG-1   # carton back to fabric
curl -u nordic:nordic123 localhost:8080/api/lots/CTN-ORG-2             # 404: another brand's lot
curl -u factory:factory123 -F file=@cut.csv localhost:8080/api/imports/cutting-report
```

Planted problems in the demo data: over-claimed recycled content (declared 50%, certified 20%, lot `FAB-REC-1`),
expired organic certificate (`FAB-ORG-2`), cutting loss of 15% against a 12% limit (`CUT-ORG-2`), orphan lot (`ORPHAN-1`).

## API

| Method and path | Who | Purpose |
|---|---|---|
| POST /api/brands, /api/parties, /api/parties/{factory}/lines, /api/styles, /api/shipments | factory | master data (FR1) |
| POST /api/events | factory | record receive, cut, sew, wash, dye, finish, pack, split, merge, ship, correct (FR2, FR4) |
| GET /api/lots/{code}, /api/trace/backward/{code}, /api/trace/forward/{code}, /api/trace/backward/style/{style} | factory, brand (own), auditor | lineage (FR3) |
| POST /api/evidence (multipart or JSON), GET /api/evidence/..., POST /api/evidence/scan | factory | certificates and test reports (FR5) |
| GET /api/footprint/{lot} | factory, brand, auditor | water, energy, CO2e (FR6) |
| POST /api/passports/generate, GET /api/passports/{key}[?version], /versions | factory (generate), brand and auditor (read) | passports (FR7, FR8) |
| GET /p/{key}, /p/{key}/qr.png, /api/public/passports/{key}, /api/public/verify/{key} | anyone | public delivery, verification (FR7, FR10, QA4) |
| POST /api/imports/{cutting-report or packing-list}, GET /api/imports/{id} | factory | CSV/XLSX import (FR9) |
| GET /api/audit/findings | auditor | problem scan (QA2) |
| GET /api/integrity/lots/{code} | factory, auditor | hash chain check (FR10) |

Import files: cutting report columns `cut_date,facility,line,input_lot,input_kg,output_lot,output_pieces,output_kg,style`;
packing list `pack_date,facility,line,input_lot,input_pieces,carton_lot,cartons,pieces_per_carton,carton_kg,style`.

## Extending (QA5)

- New process step, certificate type or emission factor: add it under `threadtrace:` in `application.yml`.
- New passport field or section: add a `@Component` implementing `PassportContributor` (give each field a visibility).
- New import format: implement `RowSource`.

## Architecture documentation

`docs/architecture/`: C4 model (Mermaid), 4+1 views, DDD glossary and context map, ADRs 001-008, ATAM utility tree and
trade-off analysis, fitness functions, requirement-to-code-to-test matrix.

## Run from GitHub

1. Create an empty repository on GitHub, then in the project folder:
   `git init && git add . && git commit -m "ThreadTrace" && git branch -M main && git remote add origin <repo-url> && git push -u origin main`
2. **Actions tab**: the `build` workflow runs `mvn test` on every push (the first real compile and test run; read the
   failures there). Run it manually with "Run workflow" to include the QA1 benchmark.
3. **Codespaces**: Code, Codespaces, Create. The dev container has Java 17 and Maven; then run
   `mvn spring-boot:run -Dspring-boot.run.profiles=demo` and open the forwarded port 8080, path `/p/SHP-002-NJ-200`.
