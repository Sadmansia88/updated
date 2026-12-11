# ThreadTrace

Garment supply-chain traceability and digital product passports (Spring Boot 3.4, Java 17, Maven).
A modular monolith: lots and hash-chained events, lineage traces, mass balance, certificates and claims,
footprint, audience-restricted passports with QR codes, factory imports, integrity verification.

## Verification status

Built and tested with Maven (Java 21 JDK, `release 17`):

- `mvn test`: all 38 tests pass (unit, architecture fitness, demo scenario, adaptability, import), also on repeated runs.
- `mvn test -Pbench`: the QA1 benchmark passes: 199,998 lots and 1,999,980 events in H2, backward trace 2 ms and
  forward trace 1 ms on a 4-core machine.
- `mvn spring-boot:run -Dspring-boot.run.profiles=demo`: the demo starts and the "Try it" requests below answer as
  described (public page, public JSON, verification, audit findings, brand scoping, QR code, import).

Fixed on the first real build: a missing `@Controller` import; `party.country` and `shipment.destination_country`
widened from `VARCHAR(2)` to `VARCHAR(64)` (the data holds country names); brand users lost their brand scope because
`InMemoryUserDetailsManager` stores plain `User` copies, so `SecurityConfig` now returns a `TtUser` itself; integration
tests now start from empty evidence and cache folders, because cached passport versions from an earlier run were loaded
into the next one.

Not tested here: the PostgreSQL profile (needs Docker) and the Neo4j comparison (not attempted).

Note: the demo data loads just after the server starts, so the first requests can answer 404 for a second or two.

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

## Public website

Open `http://localhost:8080/` (no login). Pages:

| Address | What it shows |
|---|---|
| `/` | All passports as cards, with search and brand filter, plus headline figures |
| `/brands/{brand}` | One brand's passports, e.g. `/brands/nordic-threads` |
| `/p/{key}` | A passport: composition, origin, certificates, care, footprint, QR code, versions, other passports |
| `/p/{key}?v=2` | An older version, with a link to the latest |
| `/p/{key}/verify` | Whether the production records behind the passport are unaltered |
| `/about` | How a passport is made |

**Live:** every page asks `/api/public/passports` every 10 seconds whether a passport was added or got a new version
(an ETag keeps the answer tiny when nothing changed). When something changed, the page swaps in the new content without
reloading, marks the card "New" or "Updated" and shows a short notice. To see it, keep `/` open and add a certificate:

```
curl -u factory:factory123 -H 'Content-Type: application/json' \
  -d '{"typeCode":"gots","issuer":"Control Union","scopeType":"LOT","scopeCode":"FAB-ORG-2","validFrom":"2026-01-01","validTo":"2030-01-01","certifiedOrganicPct":100}' \
  localhost:8080/api/evidence
```

The "Organic shirt" card turns to version 2 within about 10 seconds. The website shows only the public view of each
passport; `PublicSiteTest` checks every page for confidential values.

## Partner dashboard (sign in)

Open `/login` (or **Partner sign-in** at the top of the website). In the demo profile the login page lists the demo
accounts; click one to fill in the form. Each role sees different pages:

| Page | Factory | Brand (`nordic`, `berline`) | Auditor |
|---|---|---|---|
| `/app` overview | all lots, alerts | own lots, own passports | everything, finding count |
| `/app/lots`, `/app/lots/{code}` | all lots, events, footprint, integrity | own brand's lots only | all lots |
| `/app/trace` backward / forward / by style (FR3) | yes | own brand's lots only | yes |
| `/app/alerts` certificate expiry (FR5) | yes | no | yes |
| `/app/findings` audit problems (FR8) | no | no | yes |
| `/app/passports/{key}` | no | brand view, marks fields the public does not see | auditor view, including addresses |

A page a role may not open shows "No access"; another brand's lot or passport answers 404, the same as one that does
not exist. The API keeps HTTP Basic; the dashboard uses a form login with a session and CSRF protection.
`DashboardTest` covers the sign-in, each role's pages and brand isolation.

## Put it on the internet (Render)

1. Sign in at https://render.com with GitHub.
2. **New**, then **Blueprint**, select this repository, then **Apply**. Render builds the `Dockerfile` using `render.yaml`.
3. After the build (about 5 minutes) the site is at `https://threadtrace-xxxx.onrender.com`. QR codes and verification
   links use that address on their own (`RENDER_EXTERNAL_URL`); set `PUBLIC_BASE_URL` to use your own domain.

The free plan sleeps after 15 minutes without visitors, so the first visit after that takes about a minute. The demo
keeps its data in memory: every start loads the demo dataset again and forgets changes. For lasting data, add a
PostgreSQL database and run with the `postgres` profile (not tested yet).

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
   `mvn spring-boot:run -Dspring-boot.run.profiles=demo` and open the forwarded port 8080 (Ports tab, globe icon).
