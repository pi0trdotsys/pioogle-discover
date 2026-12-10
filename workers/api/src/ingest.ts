import { dueSources, markFailure, markSuccess, pruneOld, reclassifyTopics, saveArticles, updateArticleImage, type Env } from "./db.ts";
import { fetchArticleImage, fetchFeed, nextFetchDelayMs } from "./fetchFeed.ts";

/**
 * Limity pojedynczego uruchomienia crona.
 *
 * Plan Workers free daje 50 podzapytań na wywołanie, więc trzymamy się budżetu:
 * 25 pobrania feedu + 15 pobrania stron artykułów (obrazki) = 40, z zapasem na
 * zapisy do D1. Przy 81 źródłach pełny cykl zajmuje ~1 h (co 4. uruchomienie).
 */
export const MAX_SOURCES_PER_RUN = 25;
export const CONCURRENCY = 5;
export const REFRESH_INTERVAL_MS = 15 * 60_000;
export const RETENTION_MS = 7 * 24 * 3_600_000;
/** Maks. obrazów do wzbogacenia na jedno źródło na cykl ingest. */
export const MAX_IMAGES_PER_SOURCE = 2;
/** Globalny budżet obrazów na CAŁE uruchomienie crona (dzieli się między źródła). */
export const MAX_IMAGES_PER_RUN = 15;
/** Ile starych artykułów przeklasyfikować w jednym uruchomieniu (po zmianie TOPIC_VERSION). */
export const RECLASSIFY_PER_RUN = 150;

export interface IngestReport {
  checked: number;
  inserted: number;
  notModified: number;
  failed: { source: string; reason: string }[];
  /** Ile artykułów zmieniło temat w tym uruchomieniu (reklasyfikacja starszych wpisów). */
  reclassified: number;
}

export async function runIngest(env: Env, now: number, fetchImpl: typeof fetch = fetch): Promise<IngestReport> {
  const due = await dueSources(env.DB, now, MAX_SOURCES_PER_RUN);
  const report: IngestReport = { checked: due.length, inserted: 0, notModified: 0, failed: [], reclassified: 0 };

  const queue = [...due];
  // Globalny budżet obrazów na to uruchomienie. `claimImages` odejmuje synchronicznie,
  // więc kolejki workerów nie zdążą wydać tego samego limitu dwa razy.
  let imageBudget = MAX_IMAGES_PER_RUN;
  const claimImages = (wanted: number): number => {
    const take = Math.max(0, Math.min(wanted, imageBudget));
    imageBudget -= take;
    return take;
  };

  const worker = async () => {
    for (let s = queue.shift(); s; s = queue.shift()) {
      const res = await fetchFeed(s, { fetchImpl, now, etag: s.etag, lastModified: s.lastModified });
      if (res.kind === "ok") {
        // Nie wstawiamy tego, co pruneOld i tak zaraz usunie (feedy potrafią zawierać stare wpisy).
        const fresh = res.articles.filter((x) => x.publishedAt >= now - RETENTION_MS);
        // Artykuły bez obrazka pobieramy stronę i uzupełniamy og:image/twitter:image.
        // Bez limitu byłoby to jedno podzapytanie na artykuł – przy 25 źródłach w cronie
        // łatwo wypadło by poza budżet 50 podzapytań planu free, więc pobieramy najwyżej
        // `MAX_IMAGES_PER_SOURCE` na źródło i tyle, ile zostało w globalnym budżecie.
        // Reszta trafia do bazy bez obrazka – pojawi się przy kolejnym pobraniu strony.
        const imageSlots = claimImages(Math.min(MAX_IMAGES_PER_SOURCE, fresh.filter((a) => !a.imageUrl).length));
        const candidates = fresh.filter((a) => !a.imageUrl).slice(0, imageSlots);
        const candidateIds = new Set(candidates.map((a) => a.id));
        const enriched = await Promise.all(
          fresh.map(async (a) => (candidateIds.has(a.id) ? { ...a, imageUrl: await fetchArticleImage(a.url, fetchImpl) } : a)),
        );
        report.inserted += await saveArticles(env.DB, enriched, now);
        // `saveArticles` to INSERT OR IGNORE, więc artykuł, który był już w bazie, dostaje
        // obrazek dopiero tutaj. Liczymy po identyfikatorach kandydatów, a nie po pozycji
        // w tablicy – inaczej artykuł z obrazkiem z feedu na początku listy zasłaniałby
        // wzbogacone wpisy dalej i ich obrazek nigdy nie trafiłby do bazy.
        let enrichedCount = 0;
        for (const a of enriched) {
          if (candidateIds.has(a.id) && a.imageUrl) {
            await updateArticleImage(env.DB, a.id, a.imageUrl);
            enrichedCount++;
          }
        }
        if (enrichedCount > 0) report.inserted += enrichedCount;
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
  // Porządkowanie nie może psuć pobierania źródeł: błąd tu to tylko log.
  try {
    report.reclassified = await reclassifyTopics(env.DB, RECLASSIFY_PER_RUN);
  } catch (e) {
    console.error("reclassify_failed", e instanceof Error ? e.message : String(e));
  }
  return report;
}
