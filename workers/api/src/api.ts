import { buildFeed, emptyProfile, type Topic } from "@pioogle/core";
import { listSources, queryArticles, stats, type ArticleQuery, type Env } from "./db.ts";

const TOPICS: ReadonlySet<string> = new Set<Topic>([
  "tech", "world", "poland", "business", "science", "sport", "culture", "gaming", "health", "other",
]);

const clampInt = (raw: string | null, def: number, lo: number, hi: number): number => {
  const n = raw === null ? NaN : Number.parseInt(raw, 10);
  return Number.isFinite(n) ? Math.min(hi, Math.max(lo, n)) : def;
};

/** Czysta funkcja – parsowanie i walidacja parametrów. Nieznane wartości są ignorowane, nie ufamy wejściu. */
export function parseArticlesQuery(url: URL, now: number): ArticleQuery {
  const p = url.searchParams;
  const topic = p.get("topic");
  const lang = p.get("lang");
  const sources = (p.get("sources") ?? "")
    .split(",")
    .map((s) => s.trim())
    .filter((s) => /^[a-z0-9_-]{1,40}$/i.test(s))
    .slice(0, 50);
  return {
    since: clampInt(p.get("since"), now - 48 * 3_600_000, 0, now),
    limit: clampInt(p.get("limit"), 100, 1, 200),
    topic: topic && TOPICS.has(topic) ? (topic as Topic) : null,
    lang: lang === "pl" || lang === "en" ? lang : null,
    sources,
  };
}

/** Pula kandydatow dla /v1/feed - ranking liczymy z tylu najnowszych artykulow, wiec tyle maksymalnie mozna przewinac. */
export const FEED_POOL = 200;

/** Przesuniecie w rankingu (stronicowanie). Nieprawidlowe wartosci daja 0. */
export function parseOffset(url: URL): number {
  return clampInt(url.searchParams.get("offset"), 0, 0, FEED_POOL);
}

function json(body: unknown, env: Env, status = 200, cacheSeconds = 0): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": env.ALLOWED_ORIGIN ?? "*",
      "cache-control": cacheSeconds > 0 ? `public, max-age=${cacheSeconds}` : "no-store",
    },
  });
}

export async function handle(request: Request, env: Env, now: number = Date.now()): Promise<Response> {
  const url = new URL(request.url);

  if (request.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "access-control-allow-origin": env.ALLOWED_ORIGIN ?? "*",
        "access-control-allow-methods": "GET, OPTIONS",
        "access-control-max-age": "86400",
      },
    });
  }
  if (request.method !== "GET") return json({ error: "method_not_allowed" }, env, 405);

  switch (url.pathname) {
    case "/v1/health":
      return json({ ok: true, ...(await stats(env.DB)) }, env);

    case "/v1/sources":
      return json({ sources: await listSources(env.DB) }, env, 200, 300);

    case "/v1/articles": {
      const q = parseArticlesQuery(url, now);
      return json({ articles: await queryArticles(env.DB, q) }, env, 200, 60);
    }

    // Wersja neutralna (bez profilu) – szybki start dla widżetu/overlay. Spersonalizowany ranking liczy klient.
    case "/v1/feed": {
      const q = parseArticlesQuery(url, now);
      // Stronicowanie: ranking jest deterministyczny i stabilny w czasie (swiezosc zanika tak samo dla wszystkich
      // wpisow), wiec klient moze prosic o kolejne porcje przez `offset` i dostaje tylko nowe pozycje.
      const offset = parseOffset(url);
      const limit = Math.min(q.limit, FEED_POOL - offset);
      const [articles, sources] = await Promise.all([queryArticles(env.DB, { ...q, limit: FEED_POOL }), listSources(env.DB)]);
      const ranked = limit > 0 ? buildFeed(articles, sources, emptyProfile(now), now, { limit: offset + limit }) : [];
      const items = ranked.slice(offset);
      // `nextOffset` = null, gdy to koniec: pelna porcja nie zostala zwrocona albo osiagnieto pule.
      const nextOffset = items.length === limit && offset + limit < FEED_POOL ? offset + limit : null;
      return json({ items, nextOffset }, env, 200, 60);
    }

    default:
      return json({ error: "not_found" }, env, 404);
  }
}
