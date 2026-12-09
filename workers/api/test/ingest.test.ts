import { test } from "node:test";
import assert from "node:assert/strict";
import { MAX_IMAGES_PER_RUN, MAX_IMAGES_PER_SOURCE, MAX_SOURCES_PER_RUN, runIngest } from "../src/ingest.ts";
import type { Env } from "../src/db.ts";

const NOW = Date.parse("2026-12-08T12:00:00Z");
const FEED = "https://t.test/rss";

/**
 * Fałszywe D1: rozpoznaje zapytania po SQL, a źródła zwraca z tablicy wejściowej.
 * Reszta (zapisy) to no-op – w teście interesuje nas liczba podzapytań do sieci.
 */
function fakeEnv(sources: string[]): Env {
  const rows = sources.map((id) => ({
    id,
    name: id,
    feed_url: `${FEED}/${id}`,
    default_topic: "tech",
    weight: 1,
    lang: "pl",
    etag: null,
    last_modified: null,
    fail_count: 0,
  }));
  const prepare = (sql: string) => ({
    bind: (..._args: unknown[]) => ({
      run: async () => ({}),
      all: async <T>(): Promise<{ results: T[] }> =>
        sql.includes("next_fetch_at") ? { results: rows as unknown as T[] } : { results: [] },
    }),
  });
  const db = {
    prepare,
    batch: async (stmts: unknown[]) => stmts.map(() => ({ meta: { changes: 1 } })),
  };
  return { DB: db as unknown as D1Database };
}

/** RSS z `items` wpisami BEZ obrazka – każdy link wskazuje inną stronę artykułu. */
function feedXml(id: string, items: number): string {
  const body = Array.from(
    { length: items },
    (_, i) =>
      `<item><title>${id} wpis ${i}</title><link>https://a.test/${id}/${i}</link>` +
      `<pubDate>Tue, 08 Dec 2026 10:00:00 GMT</pubDate></item>`,
  ).join("");
  return `<?xml version="1.0"?><rss><channel>${body}</channel></rss>`;
}

/**
 * Zwraca `fetchImpl`, który liczy pobrania stron artykułów (wywołania spoza feedu).
 * To dokładnie te podzapytania, których limituje budżet crona.
 */
function countingFetch(sources: string[], itemsPerSource: number) {
  const feeds = new Map(sources.map((id) => [`${FEED}/${id}`, feedXml(id, itemsPerSource)]));
  const counts = { feed: 0, page: 0 };
  const impl = (async (input: RequestInfo | URL) => {
    const url = String(input);
    const xml = feeds.get(url);
    if (xml !== undefined) {
      counts.feed++;
      return new Response(xml, { headers: { "content-type": "application/rss+xml" } });
    }
    counts.page++;
    return new Response(`<html><head><meta property="og:image" content="https://img.test/${encodeURIComponent(url)}.jpg"></head></html>`, {
      headers: { "content-type": "text/html" },
    });
  }) as typeof fetch;
  return { impl, counts };
}

test("ingest: jedno źródło pobiera najwyżej MAX_IMAGES_PER_SOURCE stron artykułów", async () => {
  const sources = ["alpha"];
  const { impl, counts } = countingFetch(sources, 10);

  await runIngest(fakeEnv(sources), NOW, impl);

  assert.equal(counts.feed, 1, "feed pobrany raz");
  assert.equal(counts.page, MAX_IMAGES_PER_SOURCE, "strony artykułów tylko do limitu na źródło");
});

test("ingest: budżet obrazów na CAŁE uruchomienie to MAX_IMAGES_PER_RUN", async () => {
  // 25 źródeł × 10 artykułów bez obrazka = 250 potencjalnych podzapytań.
  // Bez globalnego limitu cron wypadłby poza budżet 50 podzapytań planu Workers free.
  const sources = Array.from({ length: MAX_SOURCES_PER_RUN }, (_, i) => `src${i}`);
  const { impl, counts } = countingFetch(sources, 10);

  const report = await runIngest(fakeEnv(sources), NOW, impl);

  assert.equal(report.checked, MAX_SOURCES_PER_RUN, "wszystkie źródła są w kolejce");
  assert.equal(counts.feed, MAX_SOURCES_PER_RUN, "każdy feed pobrany dokładnie raz");
  assert.ok(counts.page <= MAX_IMAGES_PER_RUN, `podzapytań ${counts.page} > budżetu ${MAX_IMAGES_PER_RUN}`);
  assert.equal(counts.page, MAX_IMAGES_PER_RUN, "budżet wykorzystany w całości, ani podzapytanie więcej");
  // 25 feedów + 15 stron = 40 < 50 podzapytań planu free (z zapasem na zapisy D1).
  assert.ok(counts.feed + counts.page < 50, `razem ${counts.feed + counts.page} podzapytań`);
});

test("ingest: artykuły z obrazkiem z feedu nie zużywają budżetu", async () => {
  const sources = ["alpha"];
  const xml =
    `<?xml version="1.0"?><rss><channel>` +
    `<item><title>ze zdjęciem</title><link>https://a.test/alpha/img</link>` +
    `<enclosure url="https://img.test/from-feed.jpg" type="image/jpeg"/>` +
    `<pubDate>Tue, 08 Dec 2026 10:00:00 GMT</pubDate></item>` +
    `</channel></rss>`;
  let pages = 0;
  const impl = (async (input: RequestInfo | URL) => {
    const url = String(input);
    if (url.startsWith(FEED)) return new Response(xml, { headers: { "content-type": "application/rss+xml" } });
    pages++;
    return new Response("<html></html>", { headers: { "content-type": "text/html" } });
  }) as typeof fetch;

  await runIngest(fakeEnv(sources), NOW, impl);

  assert.equal(pages, 0, "artykuł z obrazkiem z feedu nie powoduje pobrania strony");
});
