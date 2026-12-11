# ADR-006: Public delivery with HTTP caching and a database-independent cache

Status: accepted

## Decision
`/p/{key}` renders a small server-side Thymeleaf page (no JavaScript, inline CSS). Responses carry a strong ETag (`key-vN`), `Cache-Control: public, max-age=300, stale-if-error=86400`, and answer 304 to `If-None-Match`. Every published public view is kept in memory and written to disk (`PublicPassportCache`, fed after commit); when the database throws a `DataAccessException`, `PublicPassportService` serves the cached view and sets `X-Served-From: cache`.

## Why
QA4: fast on a throttled mobile connection (tiny HTML, compression, caching) and still served when the database is down.

## Consequences
Only public views are cached, so a cache leak cannot expose confidential data. A passport never published since start-up and not on disk cannot be served during an outage. The "under 2 seconds on throttled mobile" figure has not been measured; the page is a few kilobytes plus a 240 px PNG QR code.

## Amendment: public website and live updates

The passport page is now part of a small public website (`PublicSiteController`: catalogue, brand pages, verification
page) that shares one stylesheet and one script. The pages still work without JavaScript; `live.js` only adds live
updates by polling `/api/public/passports`, whose ETag changes when a passport is added or gets a new version
(`Cache-Control: no-cache`, so every poll revalidates and an unchanged answer is a 304). The passport page ETag now also
names the latest version (`key-vN-of-M`), because the page lists the versions. Polling was chosen over server-sent
events because it passes through any proxy or free hosting plan and costs one small request per open page every
10 seconds. The website reads only public views, and falls back to the cache like the passport page.
