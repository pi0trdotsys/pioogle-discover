# @pioogle/api (Edge API)

Cloudflare Worker + D1. A cron job (every 15 min) fetches RSS/Atom feeds through `@pioogle/core`,
stores articles for 7 days and serves them as JSON. **Ranking happens on the device**, so the server never sees a profile.

Cron pobiera feedy co 15 min przez `@pioogle/core`, trzyma artykuły 7 dni i wystawia je jako JSON.
**Ranking liczy klient**, więc serwer nie widzi profilu użytkownika.

## Endpoints

| Method | Path | Description |
|---|---|---|
| GET | `/v1/health` | `{ ok, sources, articles, lastFetchedAt }` |
| GET | `/v1/sources` | Source list (cached 5 min) |
| GET | `/v1/articles` | Articles, newest first. Query: `since` (epoch ms, default 48 h), `limit` (1–200, default 100), `topic`, `lang` (`pl`/`en`), `sources` (comma-separated ids, only the first 50 are used) |
| GET | `/v1/feed` | Neutral ranking (no profile) for quick start of the widget/overlay. Query as above, plus `offset` (0–200) for the next page; the answer has `nextOffset`, which is `null` at the end |

Invalid query values are ignored, never interpolated into SQL (all queries use bound parameters).
A `sources` list with no valid ids means "no source filter".

## Run locally

```bash
npm install                      # from the repo root (workspaces)
cd workers/api
npx wrangler d1 migrations apply pioogle --local
npm run dev                      # http://127.0.0.1:8787
curl http://127.0.0.1:8787/cdn-cgi/handler/scheduled    # trigger the cron by hand
curl "http://127.0.0.1:8787/v1/articles?limit=5&lang=pl"
```

> **Windows:** if SQLite fails with `SQLITE_CANTOPEN`, the state path is too long. Use a short one:
> `--persist-to C:/Users/you/pw` on both the `d1` command and `wrangler dev`.

## Deploy

```bash
npx wrangler d1 create pioogle           # copy database_id into wrangler.toml
npm run db:migrate:remote
npm run deploy
```

Set `ALLOWED_ORIGIN` in `wrangler.toml` to the domain of the web app.

## Behaviour worth knowing

- **Conditional GET** (`ETag` / `Last-Modified`), 8 s timeout, 3 MB body cap, charset detection (some Polish sites serve ISO-8859-2).
- **Backoff** after failures: 15 min × 2^n, capped at 6 h.
- Articles are de-duplicated by canonical URL (tracking parameters stripped). Story clustering is done by the client (core).
- Only `https://` feeds are accepted (enforced by a `CHECK` in the schema). Sources come from the seed migration, never from user input.
- The fetcher identifies itself with a generic `User-Agent` and no contact details.

## Limits and caveats

- Deployed at `https://pioogle-api.pioogle.workers.dev`; the Android app uses this address by default.
- Per run at most 25 due sources are processed (5 in parallel) and at most 15 article pages are read for a missing picture.
  This keeps a run within the 50 subrequests of the Workers **free** plan (check current limits). All sources are read in
  about an hour. Adding many more makes that longer, or needs the paid plan and a higher `MAX_SOURCES_PER_RUN`.
- Seed feed URLs were checked on 2026-12-08. Feeds change; a dead feed backs off automatically and shows up in logs.
- Respect each publisher's terms. The API stores titles, short summaries and links, not full article text.

## Tests

`npm test` runs unit tests (fetching, charset, backoff, query validation) and tests of the endpoints and database
queries on the real schema, in SQLite (`test/d1.test.ts`).
