import { guessTopic, TOPIC_VERSION } from "@pioogle/core";
import type { Article, Source, Topic } from "@pioogle/core";

export interface Env {
  DB: D1Database;
  ALLOWED_ORIGIN?: string;
}

interface SourceRow {
  id: string;
  name: string;
  feed_url: string;
  default_topic: string;
  weight: number;
  lang: "pl" | "en";
  etag: string | null;
  last_modified: string | null;
  fail_count: number;
}

export interface DueSource extends Source {
  etag: string | null;
  lastModified: string | null;
  failCount: number;
}

const toSource = (r: SourceRow): Source => ({
  id: r.id,
  name: r.name,
  feedUrl: r.feed_url,
  defaultTopic: r.default_topic as Topic,
  weight: r.weight,
  lang: r.lang,
});

export async function listSources(db: D1Database): Promise<Source[]> {
  const { results } = await db.prepare("SELECT * FROM sources ORDER BY name").all<SourceRow>();
  return results.map(toSource);
}

export async function dueSources(db: D1Database, now: number, limit: number): Promise<DueSource[]> {
  const { results } = await db
    .prepare("SELECT * FROM sources WHERE next_fetch_at <= ?1 ORDER BY next_fetch_at ASC LIMIT ?2")
    .bind(now, limit)
    .all<SourceRow>();
  return results.map((r) => ({ ...toSource(r), etag: r.etag, lastModified: r.last_modified, failCount: r.fail_count }));
}

/** INSERT OR IGNORE: pierwszy zapis wygrywa, ponowne pobranie tego samego URL nic nie zmienia. */
export async function saveArticles(db: D1Database, articles: Article[], fetchedAt: number): Promise<number> {
  if (articles.length === 0) return 0;
  const stmt = db.prepare(
    `INSERT OR IGNORE INTO articles (id, source_id, title, url, summary, image_url, published_at, topic, fetched_at, topic_v)
     VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10)`,
  );
  let inserted = 0;
  for (let i = 0; i < articles.length; i += 50) {
    const chunk = articles.slice(i, i + 50);
    const res = await db.batch(
      chunk.map((a) =>
        stmt.bind(a.id, a.sourceId, a.title, a.url, a.summary, a.imageUrl ?? null, a.publishedAt, a.topic, fetchedAt, TOPIC_VERSION),
      ),
    );
    inserted += res.reduce((n, r) => n + (r.meta.changes ?? 0), 0);
  }
  return inserted;
}

export async function markSuccess(
  db: D1Database,
  id: string,
  v: { etag: string | null; lastModified: string | null } | null,
  now: number,
  intervalMs: number,
): Promise<void> {
  // v === null → 304 Not Modified: zachowaj dotychczasowe walidatory.
  await db
    .prepare(
      `UPDATE sources SET etag = COALESCE(?2, etag), last_modified = COALESCE(?3, last_modified),
         last_fetched_at = ?4, fail_count = 0, next_fetch_at = ?5 WHERE id = ?1`,
    )
    .bind(id, v?.etag ?? null, v?.lastModified ?? null, now, now + intervalMs)
    .run();
}

export async function markFailure(db: D1Database, id: string, now: number, failCount: number, delayMs: number): Promise<void> {
  await db
    .prepare("UPDATE sources SET fail_count = ?2, last_fetched_at = ?3, next_fetch_at = ?4 WHERE id = ?1")
    .bind(id, failCount, now, now + delayMs)
    .run();
}

export async function updateArticleImage(db: D1Database, id: string, imageUrl: string): Promise<void> {
  await db.prepare("UPDATE articles SET image_url = ?2 WHERE id = ?1").bind(id, imageUrl).run();
}

/**
 * Przeklasyfikowuje artykuły oznaczone starszą wersją klasyfikatora (najnowsze najpierw, `limit` na wywołanie).
 * Dwa podzapytania D1 (SELECT + batch UPDATE), więc mieści się w budżecie crona. Zwraca liczbę zmienionych tematów.
 */
export async function reclassifyTopics(db: D1Database, limit: number): Promise<number> {
  const { results } = await db
    .prepare(
      `SELECT a.id, a.title, a.summary, a.url, a.topic, s.default_topic AS fallback
         FROM articles a JOIN sources s ON s.id = a.source_id
        WHERE a.topic_v < ?1 ORDER BY a.published_at DESC LIMIT ?2`,
    )
    .bind(TOPIC_VERSION, limit)
    .all<{ id: string; title: string; summary: string; url: string; topic: string; fallback: string }>();
  if (results.length === 0) return 0;
  const upd = db.prepare("UPDATE articles SET topic = ?2, topic_v = ?3 WHERE id = ?1");
  let changed = 0;
  const stmts = results.map((r) => {
    const topic = guessTopic(`${r.title} ${r.summary}`, r.fallback as Topic, { title: r.title, url: r.url });
    if (topic !== r.topic) changed++;
    return upd.bind(r.id, topic, TOPIC_VERSION);
  });
  await db.batch(stmts);
  return changed;
}

export async function pruneOld(db: D1Database, olderThan: number): Promise<void> {
  await db.prepare("DELETE FROM articles WHERE published_at < ?1").bind(olderThan).run();
}

export interface ArticleQuery {
  since: number;
  limit: number;
  topic: Topic | null;
  lang: "pl" | "en" | null;
  sources: string[];
}

interface ArticleRow {
  id: string;
  source_id: string;
  title: string;
  url: string;
  summary: string;
  image_url: string | null;
  published_at: number;
  topic: string;
}

export async function queryArticles(db: D1Database, q: ArticleQuery): Promise<Article[]> {
  const where = ["a.published_at > ?1"];
  const params: (string | number)[] = [q.since];
  if (q.topic) {
    params.push(q.topic);
    where.push(`a.topic = ?${params.length}`);
  }
  if (q.lang) {
    params.push(q.lang);
    where.push(`s.lang = ?${params.length}`);
  }
  if (q.sources.length > 0) {
    // Jeden parametr z całą listą, bo D1 przyjmuje najwyżej 100 parametrów w zapytaniu.
    params.push(JSON.stringify(q.sources));
    where.push(`a.source_id IN (SELECT value FROM json_each(?${params.length}))`);
  }
  params.push(q.limit);
  const sql = `SELECT a.id, a.source_id, a.title, a.url, a.summary, a.image_url, a.published_at, a.topic
               FROM articles a JOIN sources s ON s.id = a.source_id
               WHERE ${where.join(" AND ")}
               ORDER BY a.published_at DESC LIMIT ?${params.length}`;
  const { results } = await db.prepare(sql).bind(...params).all<ArticleRow>();
  return results.map((r) => ({
    id: r.id,
    sourceId: r.source_id,
    title: r.title,
    url: r.url,
    summary: r.summary,
    ...(r.image_url ? { imageUrl: r.image_url } : {}),
    publishedAt: r.published_at,
    topic: r.topic as Topic,
  }));
}

export async function stats(db: D1Database): Promise<{ sources: number; articles: number; lastFetchedAt: number | null }> {
  const row = await db
    .prepare(
      `SELECT (SELECT COUNT(*) FROM sources) AS sources, (SELECT COUNT(*) FROM articles) AS articles,
              (SELECT MAX(last_fetched_at) FROM sources) AS last`,
    )
    .first<{ sources: number; articles: number; last: number | null }>();
  return { sources: row?.sources ?? 0, articles: row?.articles ?? 0, lastFetchedAt: row?.last ?? null };
}
