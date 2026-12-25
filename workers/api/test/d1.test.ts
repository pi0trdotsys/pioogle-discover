import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { handle } from "../src/api.ts";
import {
  listSources,
  dueSources,
  saveArticles,
  markSuccess,
  markFailure,
  updateArticleImage,
  pruneOld,
  queryArticles,
  reclassifyTopics,
  stats,
  type Env,
} from "../src/db.ts";
import { MAX_SOURCES_PER_RUN, MAX_IMAGES_PER_RUN, REFRESH_INTERVAL_MS } from "../src/ingest.ts";
import { nextFetchDelayMs } from "../src/fetchFeed.ts";
import type { Article } from "@pioogle/core";

const NOW = Date.parse("2026-12-08T12:00:00Z");
const H = 3_600_000;

/**
 * Fałszywe D1 na prawdziwym SQLite (`node:sqlite`, wbudowany w Node 24).
 * Wykonuje PRAWDZIWY SQL z `db.ts` na PRAWDZIWYM schemacie z migracji
 * `0001_init.sql` — więc CHECK-e, bound parameters, ORDER BY i LIMIT
 * są testowane naprawdę, a nie na mocku, który udaje, że działa.
 * Bez wranglera i bez sieci: `npm test` w `workers/api` wystarczy.
 */
type Row = Record<string, unknown>;

class FakeStmt {
  readonly #db: DatabaseSync;
  readonly #sql: string;
  readonly #params: unknown[];

  constructor(db: DatabaseSync, sql: string, params: unknown[] = []) {
    this.#db = db;
    this.#sql = sql;
    this.#params = params;
  }

  bind(...params: unknown[]): FakeStmt {
    return new FakeStmt(this.#db, this.#sql, params);
  }

  all<T = Row>(): { results: T[] } {
    const rows = this.#db
      .prepare(this.#sql)
      .all(...this.#params)
      .map((r) => ({ ...(r as Row) }));
    return { results: rows as T[] };
  }

  first<T = Row>(): T | null {
    return this.all<T>().results[0] ?? null;
  }

  run(): { meta: { changes: number } } {
    const res = this.#db.prepare(this.#sql).run(...this.#params);
    return { meta: { changes: res.changes } };
  }
}

class FakeD1 {
  readonly db = new DatabaseSync(":memory:");

  constructor() {
    this.db.exec(readFileSync(new URL("../migrations/0001_init.sql", import.meta.url), "utf8"));
    // Migracje zmieniające schemat tabel (reszta to dane źródeł).
    this.db.exec(readFileSync(new URL("../migrations/0009_topic_version.sql", import.meta.url), "utf8"));
  }

  prepare(sql: string): FakeStmt {
    return new FakeStmt(this.db, sql);
  }

  async batch(stmts: FakeStmt[]): Promise<{ meta: { changes: number } }[]> {
    return stmts.map((s) => s.run());
  }
}

function fakeEnv(): { env: Env; d1: FakeD1 } {
  const d1 = new FakeD1();
  return { env: { DB: d1 as unknown as D1Database, ALLOWED_ORIGIN: "*" }, d1 };
}

interface SeedSource {
  id: string;
  name?: string;
  feedUrl?: string;
  topic?: string;
  weight?: number;
  lang?: string;
  nextFetchAt?: number;
}

function seedSource(d1: FakeD1, s: SeedSource): void {
  d1.db
    .prepare(
      "INSERT INTO sources (id, name, feed_url, default_topic, weight, lang, next_fetch_at) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
    )
    .run(s.id, s.name ?? s.id, s.feedUrl ?? `https://${s.id}.test/rss`, s.topic ?? "tech", s.weight ?? 1, s.lang ?? "pl", s.nextFetchAt ?? 0);
}

function sourceRow(d1: FakeD1, id: string): Row {
  return d1.db.prepare("SELECT * FROM sources WHERE id = ?1").get(id) as Row;
}

function article(id: string, over: Partial<Article> = {}): Article {
  return {
    id,
    sourceId: "spidersweb",
    title: `Tytuł ${id}`,
    url: `https://x.pl/${id}`,
    summary: "",
    publishedAt: NOW - H,
    topic: "tech",
    ...over,
  };
}

async function seeded(): Promise<{ env: Env; d1: FakeD1 }> {
  const { env, d1 } = fakeEnv();
  seedSource(d1, { id: "spidersweb", name: "Spider's Web", lang: "pl", topic: "tech", weight: 1 });
  seedSource(d1, { id: "verge", name: "The Verge", feedUrl: "https://www.theverge.com/rss/index.xml", lang: "en", topic: "tech", weight: 0.9 });
  seedSource(d1, { id: "nasa", name: "NASA", feedUrl: "https://www.nasa.gov/feed/", lang: "en", topic: "science", weight: 1.1 });
  // Tytuły celowo różne: buildFeed klastruje wpisy o podobnych tytułach,
  // więc "Tytuł a1" / "Tytuł a2" zlałyby się w jeden klaster.
  const inserted = await saveArticles(env.DB, [
    article("a1", { title: "Nowy procesor graficzny w testach", publishedAt: NOW - 10 * 60_000 }),
    article("a2", { title: "Sonda kosmiczna bada księżyce Jowisza", sourceId: "verge", publishedAt: NOW - 2 * H, topic: "tech" }),
    article("a3", { title: "Przeglądarka internetowa z nowym silnikiem", sourceId: "nasa", publishedAt: NOW - 3 * H, topic: "science" }),
    article("a4", { title: "Turniej szachowy w Warszawie", publishedAt: NOW - 50 * H, topic: "tech" }),
  ], NOW);
  assert.equal(inserted, 4);
  return { env, d1 };
}

const q = (since: number, over: Record<string, unknown> = {}) => ({
  since,
  limit: 100,
  topic: null,
  lang: null,
  sources: [],
  ...over,
});

// ---------------------------------------------------------------------------
// db.ts: odczyty
// ---------------------------------------------------------------------------

test("d1 listSources: zwraca źródła posortowane po nazwie", async () => {
  const { env } = await seeded();
  const sources = await listSources(env.DB);
  assert.deepEqual(
    sources.map((s) => s.id),
    ["nasa", "spidersweb", "verge"],
  );
  assert.equal(sources[0]!.name, "NASA");
  assert.equal(sources[0]!.feedUrl, "https://www.nasa.gov/feed/");
  assert.equal(sources[0]!.defaultTopic, "science");
  assert.equal(sources[0]!.lang, "en");
});

test("d1 stats: liczy źródła i artykuły, lastFetchedAt to MAX", async () => {
  const { env, d1 } = await seeded();
  d1.db.prepare("UPDATE sources SET last_fetched_at = ?1 WHERE id = 'spidersweb'").run(NOW - H);
  d1.db.prepare("UPDATE sources SET last_fetched_at = ?1 WHERE id = 'verge'").run(NOW - 2 * H);
  assert.deepEqual(await stats(env.DB), { sources: 3, articles: 4, lastFetchedAt: NOW - H });
});

test("d1 stats: pusta baza to 0/0/null", async () => {
  const { env } = fakeEnv();
  assert.deepEqual(await stats(env.DB), { sources: 0, articles: 0, lastFetchedAt: null });
});

test("d1 saveArticles: wstawia i liczy, duplikat id/url to INSERT OR IGNORE", async () => {
  const { env, d1 } = fakeEnv();
  seedSource(d1, { id: "spidersweb" });
  const a = article("a1");
  assert.equal(await saveArticles(env.DB, [a], NOW), 1);
  assert.equal(await saveArticles(env.DB, [a], NOW), 0, "ten sam artykuł drugi raz nie wstawia nic");
  assert.equal(await saveArticles(env.DB, [article("a2", { url: a.url })], NOW), 0, "ten sam URL pod innym id też nie");
  assert.equal(await saveArticles(env.DB, [article("a3")], NOW), 1);
  assert.equal(await saveArticles(env.DB, [], NOW), 0, "pusta lista to 0 bez zapytania");
  assert.equal((await stats(env.DB)).articles, 2);
});

test("d1 queryArticles: najnowsze pierwsze, limit i since", async () => {
  const { env } = await seeded();
  const all = await queryArticles(env.DB, q(0));
  assert.deepEqual(
    all.map((a) => a.id),
    ["a1", "a2", "a3", "a4"],
  );
  assert.deepEqual(
    (await queryArticles(env.DB, q(0, { limit: 2 }))).map((a) => a.id),
    ["a1", "a2"],
  );
  assert.deepEqual(
    (await queryArticles(env.DB, q(NOW - 90 * 60_000))).map((a) => a.id),
    ["a1"],
    "since jest ścisłe: published_at > since",
  );
});

test("d1 queryArticles: filtr topic, lang i sources", async () => {
  const { env } = await seeded();
  assert.deepEqual(
    (await queryArticles(env.DB, q(0, { topic: "science" }))).map((a) => a.id),
    ["a3"],
  );
  assert.deepEqual(
    (await queryArticles(env.DB, q(0, { lang: "pl" }))).map((a) => a.id),
    ["a1", "a4"],
    "lang pochodzi ze źródła, nie z artykułu",
  );
  assert.deepEqual(
    (await queryArticles(env.DB, q(0, { lang: "en" }))).map((a) => a.id),
    ["a2", "a3"],
  );
  assert.deepEqual(
    (await queryArticles(env.DB, q(0, { sources: ["verge", "nasa"] }))).map((a) => a.id),
    ["a2", "a3"],
  );
  assert.deepEqual(
    (await queryArticles(env.DB, q(0, { topic: "tech", lang: "en", sources: ["verge"] }))).map((a) => a.id),
    ["a2"],
    "filtry łączą się przez AND",
  );
});

test("d1 queryArticles: nieznane źródło i pusta lista źródeł", async () => {
  const { env } = await seeded();
  assert.deepEqual(await queryArticles(env.DB, q(0, { sources: ["nieistnieje"] })), []);
  assert.equal((await queryArticles(env.DB, q(0, { sources: [] }))).length, 4, "pusta lista źródeł = brak filtra");
});

test("d1 queryArticles: wstrzyknięcie SQL jest bindowane, nie interpolowane", async () => {
  const { env } = await seeded();
  // Wartości trafiają do SQL tylko jako bound parameters (?1, ?2, ...),
  // więc nawet jawnie wrogie stringi nie zmieniają znaczenia zapytania.
  assert.deepEqual(await queryArticles(env.DB, q(0, { sources: ["x' OR '1'='1"] })), []);
  assert.deepEqual(await queryArticles(env.DB, q(0, { topic: "tech' OR '1'='1" as never })), []);
  assert.deepEqual(await queryArticles(env.DB, q(0, { sources: ["spidersweb'); DROP TABLE articles; --"] })), []);
  assert.equal((await stats(env.DB)).articles, 4, "baza cała po próbach wstrzyknięcia");
});

// ---------------------------------------------------------------------------
// db.ts: schemat i zapisy
// ---------------------------------------------------------------------------

test("d1 schema: CHECK wymusza https://, wagę 0..2 i lang pl/en", async () => {
  const { d1 } = fakeEnv();
  const insert = (id: string, feedUrl: string, weight: number, lang: string) =>
    d1.db
      .prepare("INSERT INTO sources (id, name, feed_url, default_topic, weight, lang) VALUES (?1, ?2, ?3, ?4, ?5, ?6)")
      .run(id, id, feedUrl, "tech", weight, lang);
  assert.throws(() => insert("http1", "http://x.pl/rss", 1, "pl"), /CHECK constraint failed/, "tylko https://");
  assert.throws(() => insert("w3", "https://x.pl/rss", 3, "pl"), /CHECK constraint failed/, "waga poza 0..2");
  assert.throws(() => insert("de1", "https://x.pl/rss", 1, "de"), /CHECK constraint failed/, "lang tylko pl/en");
  insert("ok1", "https://x.pl/rss", 1, "en");
  assert.equal(sourceRow(d1, "ok1").feed_url, "https://x.pl/rss");
});

test("d1 dueSources: tylko zaległe, po next_fetch_at, z limitem MAX_SOURCES_PER_RUN", async () => {
  const { env, d1 } = fakeEnv();
  for (let i = 0; i < 30; i++) seedSource(d1, { id: `s${String(i).padStart(2, "0")}`, nextFetchAt: i });
  seedSource(d1, { id: "przyszle", nextFetchAt: NOW + H });
  const due = await dueSources(env.DB, NOW, MAX_SOURCES_PER_RUN);
  assert.equal(due.length, MAX_SOURCES_PER_RUN, "limit ucina do 25, nawet gdy zaległych jest 30");
  assert.deepEqual(
    due.map((s) => s.id),
    Array.from({ length: 25 }, (_, i) => `s${String(i).padStart(2, "0")}`),
    "najstarsze next_fetch_at pierwsze",
  );
  assert.ok(!due.some((s) => s.id === "przyszle"));
  assert.equal((await dueSources(env.DB, NOW, 2)).length, 2, "mniejszy limit też działa");
});

test("d1 budget: MAX_SOURCES_PER_RUN + MAX_IMAGES_PER_RUN mieści się w 50 podzapytań planu free", () => {
  // 25 pobrań feedu + 15 pobrań stron artykułów = 40 < 50. Podniesienie
  // któregokolwiek limitu bez zmiany drugiego psuje ten budżet.
  assert.equal(MAX_SOURCES_PER_RUN, 25);
  assert.equal(MAX_IMAGES_PER_RUN, 15);
  assert.ok(MAX_SOURCES_PER_RUN + MAX_IMAGES_PER_RUN < 50);
  assert.equal(MAX_SOURCES_PER_RUN + MAX_IMAGES_PER_RUN, 40);
});

test("d1 markSuccess: zeruje fail_count, ustawia next_fetch_at i walidatory; 304 zachowuje etag", async () => {
  const { env, d1 } = fakeEnv();
  seedSource(d1, { id: "spidersweb" });
  d1.db.prepare("UPDATE sources SET etag = '\"stare\"', last_modified = 'stare', fail_count = 3 WHERE id = 'spidersweb'").run();
  await markSuccess(env.DB, "spidersweb", { etag: '"nowe"', lastModified: "nowe" }, NOW, REFRESH_INTERVAL_MS);
  let row = sourceRow(d1, "spidersweb");
  assert.equal(row.fail_count, 0);
  assert.equal(row.next_fetch_at, NOW + REFRESH_INTERVAL_MS);
  assert.equal(row.etag, '"nowe"');
  assert.equal(row.last_modified, "nowe");
  assert.equal(row.last_fetched_at, NOW);
  await markSuccess(env.DB, "spidersweb", null, NOW + H, REFRESH_INTERVAL_MS);
  row = sourceRow(d1, "spidersweb");
  assert.equal(row.etag, '"nowe"', "304 (null) nie nadpisuje walidatorów");
  assert.equal(row.last_modified, "nowe");
});

test("d1 markFailure: ustawia fail_count i backoff, źródło znika z due do czasu", async () => {
  const { env, d1 } = fakeEnv();
  seedSource(d1, { id: "spidersweb" });
  assert.equal(nextFetchDelayMs(1), 30 * 60_000, "backoff po 1. błędzie to 30 min");
  await markFailure(env.DB, "spidersweb", NOW, 1, nextFetchDelayMs(1));
  const row = sourceRow(d1, "spidersweb");
  assert.equal(row.fail_count, 1);
  assert.equal(row.last_fetched_at, NOW);
  assert.equal(row.next_fetch_at, NOW + 30 * 60_000);
  assert.deepEqual(await dueSources(env.DB, NOW, 10), [], "w backoffie źródło nie jest due");
  assert.equal((await dueSources(env.DB, NOW + 31 * 60_000, 10)).length, 1, "po backoffie wraca do kolejki");
});

test("d1 updateArticleImage: aktualizuje tylko wskazany artykuł", async () => {
  const { env } = await seeded();
  await updateArticleImage(env.DB, "a1", "https://img.test/a1.jpg");
  const rows = await queryArticles(env.DB, q(0, { sources: ["spidersweb"] }));
  assert.equal(rows.find((a) => a.id === "a1")!.imageUrl, "https://img.test/a1.jpg");
  assert.equal(rows.find((a) => a.id === "a4")!.imageUrl, undefined, "pozostałe bez zmian");
});

test("d1 pruneOld: usuwa starsze niż próg, nowsze zostają", async () => {
  const { env } = await seeded();
  await pruneOld(env.DB, NOW - 7 * 24 * H);
  assert.deepEqual(
    (await queryArticles(env.DB, q(0))).map((a) => a.id),
    ["a1", "a2", "a3", "a4"],
    "nic nie jest starsze niż 7 dni, więc nic nie znika",
  );
  const old = article("stary", { publishedAt: NOW - 8 * 24 * H });
  assert.equal(await saveArticles(env.DB, [old], NOW), 1);
  await pruneOld(env.DB, NOW - 7 * 24 * H);
  assert.deepEqual(
    (await queryArticles(env.DB, q(0))).map((a) => a.id),
    ["a1", "a2", "a3", "a4"],
    "tylko wpis starszy niż 7 dni znika",
  );
});

// ---------------------------------------------------------------------------
// api.ts: handle() na prawdziwym D1
// ---------------------------------------------------------------------------

async function get(env: Env, path: string, method = "GET"): Promise<{ res: Response; body: Record<string, unknown> }> {
  const res = await handle(new Request(`https://x${path}`, { method }), env, NOW);
  const body = (await res.json()) as Record<string, unknown>;
  return { res, body };
}

test("api handle /v1/health: ok, liczby i lastFetchedAt", async () => {
  const { env, d1 } = await seeded();
  d1.db.prepare("UPDATE sources SET last_fetched_at = ?1 WHERE id = 'spidersweb'").run(NOW - H);
  const { res, body } = await get(env, "/v1/health");
  assert.equal(res.status, 200);
  assert.deepEqual(body, { ok: true, sources: 3, articles: 4, lastFetchedAt: NOW - H });
  assert.equal(res.headers.get("cache-control"), "no-store");
  const empty = await get(fakeEnv().env, "/v1/health");
  assert.deepEqual(empty.body, { ok: true, sources: 0, articles: 0, lastFetchedAt: null });
});

test("api handle /v1/sources: lista i cache 5 min", async () => {
  const { env } = await seeded();
  const { res, body } = await get(env, "/v1/sources");
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("cache-control"), "public, max-age=300");
  assert.equal(res.headers.get("access-control-allow-origin"), "*");
  const sources = body.sources as { id: string }[];
  assert.deepEqual(
    sources.map((s) => s.id),
    ["nasa", "spidersweb", "verge"],
  );
});

test("api handle /v1/articles: filtry z query string i przycięcie limitu", async () => {
  const { env } = await seeded();
  const all = await get(env, "/v1/articles");
  assert.equal((all.body.articles as unknown[]).length, 3, "domyślne since 48 h ucina a4 (50 h)");
  assert.equal(all.res.headers.get("cache-control"), "public, max-age=60");
  const two = await get(env, "/v1/articles?limit=2");
  assert.deepEqual(
    (two.body.articles as { id: string }[]).map((a) => a.id),
    ["a1", "a2"],
  );
  const one = await get(env, "/v1/articles?limit=0");
  assert.equal((one.body.articles as unknown[]).length, 1, "limit poniżej 1 przycina do 1");
  const pl = await get(env, "/v1/articles?lang=pl&topic=tech");
  assert.deepEqual(
    (pl.body.articles as { id: string }[]).map((a) => a.id),
    ["a1"],
  );
});

test("api handle /v1/articles: nieprawidłowe wartości query są ignorowane", async () => {
  const { env } = await seeded();
  const { res, body } = await get(env, "/v1/articles?topic=drop%20table&lang=de&limit=abc&since=nie-liczba");
  assert.equal(res.status, 200);
  assert.equal((body.articles as unknown[]).length, 3, "wartości domyślne: limit 100, since 48 h, bez filtra topic/lang");
  const future = await get(env, `/v1/articles?since=${NOW + 10 ** 9}`);
  assert.equal((future.body.articles as unknown[]).length, 0, "since z przyszłości przycina do teraz, więc nic nie jest nowsze");
});

test("api handle /v1/articles: próba wstrzyknięcia SQL w URL nie psuje bazy", async () => {
  const { env } = await seeded();
  const { res, body } = await get(env, "/v1/articles?sources=x%27%20OR%20%271%27%3D%271&topic=tech%27%3B--");
  assert.equal(res.status, 200);
  assert.equal((body.articles as unknown[]).length, 3, "nieprawidłowe id źródeł wypadają z listy, nie filtrują");
  const health = await get(env, "/v1/health");
  assert.deepEqual(health.body, { ok: true, sources: 3, articles: 4, lastFetchedAt: null }, "baza cała po próbie wstrzyknięcia");
});

test("api handle: każde wybrane źródło trafia do wyniku, także setne na liście", async () => {
  const { env, d1 } = fakeEnv();
  const ids = Array.from({ length: 120 }, (_, i) => `zrodlo-${i}`);
  for (const id of ids) seedSource(d1, { id });
  await saveArticles(env.DB, ids.map((id, i) => article(`w-${i}`, { sourceId: id, publishedAt: NOW - (i + 1) * 1000 })), NOW);
  const { body } = await get(env, `/v1/articles?limit=200&sources=${ids.slice(1).join(",")}`);
  assert.deepEqual(
    (body.articles as { sourceId: string }[]).map((a) => a.sourceId),
    ids.slice(1),
    "119 wybranych jest, a niewybranego nie ma",
  );
});

test("queryArticles: lista źródeł zajmuje jeden parametr, bo D1 przyjmuje ich najwyżej 100", async () => {
  const { env, d1 } = await seeded();
  let bound = 0;
  const db = {
    prepare: (sql: string) => ({ bind: (...params: unknown[]) => ((bound = params.length), d1.prepare(sql).bind(...params)) }),
  } as unknown as D1Database;
  await queryArticles(db, { ...q(0), sources: Array.from({ length: 300 }, (_, i) => `s${i}`) });
  assert.ok(bound <= 100, `parametrów: ${bound}`);
});

test("api handle /v1/feed: neutralny ranking, limit i powody", async () => {
  const { env } = await seeded();
  const { res, body } = await get(env, "/v1/feed?limit=2");
  assert.equal(res.status, 200);
  const items = body.items as { article: { id: string }; score: number; reasons: string[] }[];
  assert.equal(items.length, 2, "limit z query działa w feedzie");
  for (const item of items) {
    assert.equal(typeof item.score, "number");
    assert.ok(Array.isArray(item.reasons) && item.reasons.length > 0, "każdy wpis ma powód wyświetlenia");
  }
  assert.equal(items[0]!.article.id, "a1", "najświeższy na górze");
  assert.equal(res.headers.get("cache-control"), "public, max-age=60");
});

test("api handle /v1/feed: offset daje kolejne porcje bez powtorzen i nextOffset", async () => {
  const { env } = await seeded();
  const first = await get(env, "/v1/feed?limit=1");
  const second = await get(env, "/v1/feed?limit=1&offset=1");
  const a = (first.body.items as { article: { id: string } }[]).map((i) => i.article.id);
  const b = (second.body.items as { article: { id: string } }[]).map((i) => i.article.id);
  assert.equal(a.length, 1);
  assert.equal(b.length, 1);
  assert.notEqual(a[0], b[0], "druga strona nie powtarza pierwszej");
  assert.equal(first.body.nextOffset, 1);
  assert.equal(second.body.nextOffset, 2);
  const all = await get(env, "/v1/feed?limit=50");
  assert.equal(all.body.nextOffset, null, "porcja krotsza niz limit = koniec");
  const past = await get(env, "/v1/feed?limit=10&offset=150");
  assert.deepEqual(past.body.items, []);
  assert.equal(past.body.nextOffset, null);
  const bad = await get(env, "/v1/feed?limit=1&offset=abc");
  assert.equal((bad.body.items as { article: { id: string } }[])[0]!.article.id, a[0], "nieprawidlowy offset = 0");
});

test("api handle: 404, 405, OPTIONS i nagłówki CORS", async () => {
  const { env } = await seeded();
  const notFound = await get(env, "/v1/nie-ma");
  assert.equal(notFound.res.status, 404);
  assert.deepEqual(notFound.body, { error: "not_found" });
  const post = await get(env, "/v1/articles", "POST");
  assert.equal(post.res.status, 405);
  assert.deepEqual(post.body, { error: "method_not_allowed" });
  const options = await handle(new Request("https://x/v1/articles", { method: "OPTIONS" }), env, NOW);
  assert.equal(options.status, 204);
  assert.equal(options.headers.get("access-control-allow-methods"), "GET, OPTIONS");
  assert.equal(options.headers.get("access-control-allow-origin"), "*");
});

test("ETag: /v1/feed zwraca 304 na If-None-Match i nowy ETag po zmianie treści", async () => {
  const { env } = await seeded();
  const first = await handle(new Request("https://api.test/v1/feed?limit=3"), env, NOW);
  assert.equal(first.status, 200);
  const etag = first.headers.get("etag")!;
  assert.match(etag, /^W\/"[0-9a-f]{16}"$/);
  assert.equal(first.headers.get("access-control-expose-headers"), "etag");

  // Ten sam stan, inna chwila (score zmienia sie ze swiezoscia) -> nadal 304, bez tresci.
  const same = await handle(new Request("https://api.test/v1/feed?limit=3", { headers: { "if-none-match": etag } }), env, NOW + 30_000);
  assert.equal(same.status, 304);
  assert.equal(await same.text(), "");
  assert.equal(same.headers.get("etag"), etag);

  // Lista z wieloma wartosciami i cudzy ETag -> 200.
  const other = await handle(new Request("https://api.test/v1/feed?limit=3", { headers: { "if-none-match": 'W/"0000000000000000", ' + etag } }), env, NOW);
  assert.equal(other.status, 304);
  const stale = await handle(new Request("https://api.test/v1/feed?limit=3", { headers: { "if-none-match": 'W/"0000000000000000"' } }), env, NOW);
  assert.equal(stale.status, 200);

  // Nowy artykul zmienia ETag.
  await saveArticles(env.DB, [article("a9", { title: "Zupełnie nowa wiadomość o robotach", publishedAt: NOW - 60_000 })], NOW);
  const changed = await handle(new Request("https://api.test/v1/feed?limit=3", { headers: { "if-none-match": etag } }), env, NOW);
  assert.equal(changed.status, 200);
  assert.notEqual(changed.headers.get("etag"), etag);
});

test("ETag: rozne strony (offset) maja rozne ETagi, /v1/sources i /v1/articles tez obsluguja 304", async () => {
  const { env } = await seeded();
  const p0 = await handle(new Request("https://api.test/v1/feed?limit=2&offset=0"), env, NOW);
  const p1 = await handle(new Request("https://api.test/v1/feed?limit=2&offset=2"), env, NOW);
  assert.notEqual(p0.headers.get("etag"), p1.headers.get("etag"));
  for (const path of ["/v1/sources", "/v1/articles"]) {
    const r = await handle(new Request("https://api.test" + path), env, NOW);
    const again = await handle(new Request("https://api.test" + path, { headers: { "if-none-match": r.headers.get("etag")! } }), env, NOW);
    assert.equal(again.status, 304, path);
  }
  const opt = await handle(new Request("https://api.test/v1/feed", { method: "OPTIONS" }), env, NOW);
  assert.match(opt.headers.get("access-control-allow-headers") ?? "", /if-none-match/);
});

test("reclassifyTopics: przeklasyfikowuje wpisy ze starej wersji partiami i oznacza je aktualna wersja", async () => {
  const { env, d1 } = await seeded();
  // Wpis zapisany starym klasyfikatorem: zle przypisany temat i topic_v = 1.
  d1.db.prepare("UPDATE articles SET topic = 'world', topic_v = 1 WHERE id = 'a1'").run();
  d1.db.prepare("UPDATE articles SET title = 'Nowy procesor graficzny i karta w testach', topic = 'other', topic_v = 1 WHERE id = 'a4'").run();
  assert.equal((d1.db.prepare("SELECT COUNT(*) AS n FROM articles WHERE topic_v < 2").get() as Row).n, 2);

  const changed = await reclassifyTopics(env.DB, 1); // limit: najnowszy najpierw (a1)
  assert.equal(changed, 1); // a1: world -> tech (domyslny temat zrodla + slowa kluczowe)
  assert.equal((d1.db.prepare("SELECT topic FROM articles WHERE id = 'a1'").get() as Row).topic, "tech");
  assert.equal((d1.db.prepare("SELECT COUNT(*) AS n FROM articles WHERE topic_v < 2").get() as Row).n, 1);
  await reclassifyTopics(env.DB, 10);
  assert.equal((d1.db.prepare("SELECT COUNT(*) AS n FROM articles WHERE topic_v < 2").get() as Row).n, 0);
  // Nic nie zostalo do zrobienia.
  assert.equal(await reclassifyTopics(env.DB, 10), 0);
  // Nowo zapisany artykul ma od razu aktualna wersje.
  await saveArticles(env.DB, [article("n1", { title: "Zupełnie inna sprawa" })], NOW);
  assert.equal((d1.db.prepare("SELECT topic_v AS v FROM articles WHERE id = 'n1'").get() as Row).v, 2);
});
