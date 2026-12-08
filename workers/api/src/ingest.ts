import { dueSources, markFailure, markSuccess, pruneOld, saveArticles, type Env } from "./db.ts";
import { fetchFeed, nextFetchDelayMs } from "./fetchFeed.ts";

/** Limity pojedynczego uruchomienia crona (Workers ograniczają liczbę podzapytań na wywołanie). */
export const MAX_SOURCES_PER_RUN = 20;
export const CONCURRENCY = 5;
export const REFRESH_INTERVAL_MS = 15 * 60_000;
export const RETENTION_MS = 7 * 24 * 3_600_000;

export interface IngestReport {
  checked: number;
  inserted: number;
  notModified: number;
  failed: { source: string; reason: string }[];
}

export async function runIngest(env: Env, now: number, fetchImpl: typeof fetch = fetch): Promise<IngestReport> {
  const due = await dueSources(env.DB, now, MAX_SOURCES_PER_RUN);
  const report: IngestReport = { checked: due.length, inserted: 0, notModified: 0, failed: [] };

  const queue = [...due];
  const worker = async () => {
    for (let s = queue.shift(); s; s = queue.shift()) {
      const res = await fetchFeed(s, { fetchImpl, now, etag: s.etag, lastModified: s.lastModified });
      if (res.kind === "ok") {
        // Nie wstawiamy tego, co pruneOld i tak zaraz usunie (feedy potrafią zawierać stare wpisy).
        const fresh = res.articles.filter((x) => x.publishedAt >= now - RETENTION_MS);
        report.inserted += await saveArticles(env.DB, fresh, now);
        await markSuccess(env.DB, s.id, res.validators, now, REFRESH_INTERVAL_MS);
      } else if (res.kind === "not_modified") {
        report.notModified++;
        await markSuccess(env.DB, s.id, null, now, REFRESH_INTERVAL_MS);
      } else {
        const fails = s.failCount + 1;
        report.failed.push({ source: s.id, reason: res.reason });
        await markFailure(env.DB, s.id, now, fails, nextFetchDelayMs(fails));
      }
    }
  };
  await Promise.all(Array.from({ length: Math.min(CONCURRENCY, due.length) }, worker));

  await pruneOld(env.DB, now - RETENTION_MS);
  return report;
}
